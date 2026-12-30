package com.hmdp.service.impl;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.dto.Result;
import com.hmdp.dto.VoucherOrderStatusDTO;
import com.hmdp.entity.SeckillVoucher;
import com.hmdp.entity.VoucherOrder;
import com.hmdp.exception.PermanentOrderException;
import com.hmdp.exception.LockBusyException;
import com.hmdp.mapper.VoucherOrderMapper;
import com.hmdp.service.ISeckillVoucherService;
import com.hmdp.service.IVoucherOrderService;
import com.hmdp.utils.RedisIdWorker;
import com.hmdp.utils.RedisConstants;
import com.hmdp.utils.UserHolder;
import com.hmdp.utils.DistributedLockManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.redisson.api.RLock;

import lombok.RequiredArgsConstructor;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * 优惠券秒杀订单服务。
 * <p>
 * 整个下单流程被拆成两个阶段：
 * 1. 请求阶段：在 Redis 中校验库存和“一人一单”，预扣库存后发送 RabbitMQ 消息，
 * 尽快向客户端返回订单号。
 * 2. 消费阶段：RabbitMQ 消费者调用 {@link #createVoucherOrder(VoucherOrder)}，
 * 在数据库事务中扣减 MySQL 库存并保存订单。
 * <p>
 * Redis 负责承接高并发流量，MySQL 保存最终订单事实；RabbitMQ 将请求处理与数据库
 * 写入解耦。消息发送失败或最终进入死信队列时，通过补偿脚本恢复 Redis 预扣库存和
 * 用户购买资格。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VoucherOrderServiceImpl
        extends ServiceImpl<VoucherOrderMapper, VoucherOrder>
        implements IVoucherOrderService {

    /**
     * 秒杀资格校验及 Redis 库存预扣脚本。
     * <p>
     * 脚本在 Redis 内一次性完成以下操作，避免多个 Redis 命令之间被其他请求插入：
     * <p>
     * 确认秒杀库存 Key 已初始化且库存大于 0；
     * 确认当前用户没有购买过该优惠券；
     * 扣减 Redis 库存，并将用户 ID 加入已购用户集合。
     *
     */
    private static final DefaultRedisScript<Long> SECKILL_SCRIPT;

    /**
     * Redis 预扣记录补偿脚本。
     * <p>
     * 只有从已购用户集合中成功删除用户时才恢复一份库存，因此重复执行补偿不会
     * 重复增加库存，具备幂等性。
     */
    private static final DefaultRedisScript<Long> SECKILL_ROLLBACK_SCRIPT;

    static {
        // DefaultRedisScript 会由 Spring Data Redis 调用 EVAL/EVALSHA 执行。
        // 设置 Long 返回类型后，Lua 返回的数字会被转换为 Java Long。
        SECKILL_SCRIPT = new DefaultRedisScript<>();
        SECKILL_SCRIPT.setLocation(new ClassPathResource("seckill.lua"));
        SECKILL_SCRIPT.setResultType(Long.class);

        SECKILL_ROLLBACK_SCRIPT = new DefaultRedisScript<>();
        SECKILL_ROLLBACK_SCRIPT.setLocation(new ClassPathResource("seckillRollback.lua"));
        SECKILL_ROLLBACK_SCRIPT.setResultType(Long.class);
    }
    private final ISeckillVoucherService seckillVoucherService;
    private final RabbitTemplate rabbitTemplate;
    private final RedisIdWorker redisIdWorker;
    private final StringRedisTemplate stringRedisTemplate;
    private final DistributedLockManager distributedLockManager;
    private final TransactionTemplate transactionTemplate;

    /**
     * 接收秒杀请求并异步创建订单。
     * <p>
     * 该方法运行在 HTTP 请求线程中，只完成 Redis 资格判断、库存预扣和消息发送，
     * 不直接写 MySQL。这样可以缩短接口响应时间，并利用 RabbitMQ 削峰。
     *
     * @param voucherId 秒杀优惠券 ID
     * @return 成功时返回预生成的订单 ID；失败时返回库存不足、重复下单等原因
     */
    @Override
    public Result seckillVoucher(Long voucherId) {
        // 登录拦截器已将当前用户保存到 UserHolder，因此这里可以直接取得用户 ID。
        Long userId = UserHolder.getUser().getId();

        // 在进入消息队列前生成全局唯一订单 ID。
        // 即使订单尚未写入数据库，也可以立即把订单号返回给客户端。
        long orderId = redisIdWorker.nextId("order");

        /*
         * KEYS 传空集合，业务参数全部通过 ARGV 传递：
         * ARGV[1] = voucherId，ARGV[2] = userId，ARGV[3] = orderId。
         *
         * Lua 脚本在 Redis 单线程执行模型下具有原子性，能够避免“先查库存再扣库存”
         * 产生竞态条件。当前脚本虽然接收 orderId，但暂未在脚本中使用该参数。
         */
        long nowMillis = System.currentTimeMillis();
        Long result = executeSeckillScript(voucherId, userId, orderId, nowMillis);
        if (result != null && result.intValue() == -2) {
            if (ensureSeckillWindowLoaded(voucherId)) {
                result = executeSeckillScript(voucherId, userId, orderId, System.currentTimeMillis());
            }
        }

        /*
         * 脚本返回码约定：
         *  0：预扣成功，可以发送订单消息；
         *  1：Redis 库存不足；
         *  2：用户已存在于该优惠券的已购集合中；
         *  3：秒杀尚未开始；
         *  4：秒杀已经结束；
         * -1 / -2：库存或时间窗口尚未初始化。
         */
        int code = result == null ? -1 : result.intValue();

        if (code != 0) {
            if (code == 1) {
                return Result.fail("库存不足");
            }
            if (code == 2) {
                return Result.fail("不能重复下单");
            }
            if (code == 3) {
                return Result.fail("秒杀尚未开始");
            }
            if (code == 4) {
                return Result.fail("秒杀已经结束");
            }
            return Result.fail("秒杀库存尚未初始化");
        }

        // 构造消息中的最小订单数据。消费端会使用这些字段完成数据库扣库存和订单落库。
        VoucherOrder order = new VoucherOrder()
                .setId(orderId)
                .setUserId(userId)
                .setVoucherId(voucherId);
        try {
            publishReservation(order);
        } catch (RuntimeException e) {
            // Redis 中保留 PENDING，定时对账会使用同一订单号重新投递。
            log.error("Initial voucher order publish failed; reservation remains pending, orderId={}",
                    orderId, e);
        }
        return Result.ok(orderId);
    }

    private Long executeSeckillScript(Long voucherId, Long userId, long orderId, long nowMillis) {
        return stringRedisTemplate.execute(
                SECKILL_SCRIPT,
                Collections.emptyList(),
                voucherId.toString(),
                userId.toString(),
                String.valueOf(orderId),
                String.valueOf(nowMillis)
        );
    }

    private boolean ensureSeckillWindowLoaded(Long voucherId) {
        SeckillVoucher voucher = seckillVoucherService.getById(voucherId);
        if (voucher == null || voucher.getBeginTime() == null || voucher.getEndTime() == null) {
            return false;
        }
        long beginMillis = voucher.getBeginTime().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        long endMillis = voucher.getEndTime().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        stringRedisTemplate.opsForHash().putAll(
                RedisConstants.SECKILL_WINDOW_KEY + voucherId,
                Map.of(
                        "beginTime", String.valueOf(beginMillis),
                        "endTime", String.valueOf(endMillis)));
        return true;
    }

    private void publishReservation(VoucherOrder order) {
        Long orderId = order.getId();
        Long voucherId = order.getVoucherId();
        Long userId = order.getUserId();
        try {
            /*
             * CorrelationData 使用订单 ID 作为消息关联标识，用于跟踪该条消息是否被
             * RabbitMQ Broker 确认。Confirm 只说明消息是否被 Broker 接收，并不代表
             * 消费者已经成功创建数据库订单。
             */
            CorrelationData correlationData = new CorrelationData(String.valueOf(orderId));
            correlationData.getFuture().whenComplete(
                    (confirm, failure) -> {
                        if (failure != null) {
                            // Confirm 通道故障不等同于 Broker 拒绝，保留 PENDING 交给对账重投。
                            log.error("RabbitMQ confirm failed, orderId={}", orderId, failure);
                            return;
                        }
                        /*
                         * nack 表示 Broker 未接收消息；returnedMessage 表示消息到达交换机
                         * 后无法根据路由键进入目标队列。两种情况都需要撤销 Redis 预扣。
                         */
                        if (!confirm.isAck() || correlationData.getReturned() != null) {
                            compensateReservation(voucherId, userId, orderId);
                            log.error("RabbitMQ rejected voucher order, orderId={}, cause={}",
                                    orderId, confirm.getReason());
                        } else {
                            markReservation(orderId, "PUBLISHED");
                        }
                    });

            // X 为秒杀交换机，XA 为路由键；订单对象序列化为 JSON 后发送。
            rabbitTemplate.convertAndSend(
                    "X",
                    "XA",
                    JSONUtil.toJsonStr(order),
                    message -> {
                        message.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
                        return message;
                    },
                    correlationData);

        } catch (RuntimeException e) {
            throw e;
        }
    }

    /**
     * 消费秒杀消息并创建数据库订单。
     * <p>
     * 该方法由 RabbitMQ 监听器通过 Spring Bean 调用，因此 {@link Transactional}
     * 事务代理能够生效。数据库库存扣减和订单保存处于同一个事务中：任一步骤抛出
     * 运行时异常，二者都会回滚。
     * <p>
     * 方法同时使用订单 ID 幂等校验、用户与优惠券维度的业务幂等校验、数据库
     * 条件更新以及分布式锁，分别应对消息重复投递、重复下单和并发超卖。
     *
     * @param voucherOrder RabbitMQ 消息反序列化得到的订单
     */
    @Override
    public void createVoucherOrder(VoucherOrder voucherOrder) {
        RLock lock = distributedLockManager.getLock(
                "lock:order:" + voucherOrder.getVoucherId() + ":" + voucherOrder.getUserId());
        boolean locked;
        try {
            // No lease time is supplied: Redisson's watchdog renews the lock while this thread owns it.
            locked = lock.tryLock(2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LockBusyException("Interrupted while waiting for voucher-order lock", e);
        }
        if (!locked) {
            throw new LockBusyException("Voucher-order lock is busy");
        }
        try {
            transactionTemplate.executeWithoutResult(
                    status -> createVoucherOrderWhileLocked(voucherOrder));
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private void createVoucherOrderWhileLocked(VoucherOrder voucherOrder) {
        // 订单主键保证同一条消息重复投递时不会重复扣减库存。
        if (getById(voucherOrder.getId()) != null) {
            markReservation(voucherOrder.getId(), "SUCCEEDED");
            return;
        }

            /*
             * 第二层幂等：“一人一单”业务检查。
             * 即便不同消息携带了不同订单 ID，只要 user_id 与 voucher_id 相同，
             * 也不会再次下单。项目还应由 (user_id, voucher_id) 唯一索引最终兜底。
             */
        Long existingOrders = query()
                    .eq("user_id", voucherOrder.getUserId())
                    .eq("voucher_id", voucherOrder.getVoucherId())
                    .count();
        if (existingOrders > 0) {
            throw new PermanentOrderException("User already owns this voucher");
        }

            /*
             * 以下保留的是经典 CAS 乐观锁方案示例：先读取库存，再要求更新时库存仍
             * 等于旧值。该方案并发冲突较多，库存仍充足时也可能因值变化而更新失败。
             */
            /*
            boolean success = seckillVoucherService.update()
                    .setSql("stock = stock - 1")
                    .eq("voucher_id", voucherOrder.getVoucherId())
                    .eq("stock", voucherOrder.getStock()) // 判断库存等于查询时的值
                    .update();
            */

            /*
             * 本项目使用数据库条件更新：
             *
             * UPDATE tb_seckill_voucher
             * SET stock = stock - 1
             * WHERE voucher_id = ? AND stock > 0
             *
             * “stock > 0”判断与扣减由一条 SQL 原子完成。多个消费者并发时，数据库
             * 会保证库存最低只能减到 0，从而防止 MySQL 层面的超卖。
             */
        LocalDateTime now = LocalDateTime.now();
        boolean stockUpdated = seckillVoucherService.update()
                    .setSql("stock = stock - 1")
                    .eq("voucher_id", voucherOrder.getVoucherId())
                    .gt("stock", 0)
                    .le("begin_time", now)
                    .ge("end_time", now)
                    .update();
        if (!stockUpdated) {
            throw new PermanentOrderException("Database stock is insufficient or seckill is not active");
        }

            /*
             * 库存扣减成功后保存订单。若 INSERT 失败，则抛出异常使前面的库存扣减
             * 一并回滚，保证“扣库存”和“创建订单”的数据库事务一致性。
             */
        try {
            if (!save(voucherOrder)) {
                throw new IllegalStateException("Failed to persist voucher order");
            }
        } catch (DuplicateKeyException e) {
            if (getById(voucherOrder.getId()) == null) {
                throw new PermanentOrderException("Duplicate voucher order");
            }
        }

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    markReservation(voucherOrder.getId(), "SUCCEEDED");
                }
            });
        } else {
            markReservation(voucherOrder.getId(), "SUCCEEDED");
        }
    }

    /**
     * 订单消息处理入口。
     * <p>
     * 当前 RabbitMQ 监听器直接调用 {@link #createVoucherOrder(VoucherOrder)}，
     * 该方法作为语义化包装暂未进入实际调用链。
     *
     * @param voucherOrder 待处理订单
     */
    @Override
    public void handleVoucherOrder(VoucherOrder voucherOrder) {
        createVoucherOrder(voucherOrder);
    }

    /**
     * 取消 Redis 中的秒杀预占。
     * <p>
     * 死信队列消费者在数据库订单最终创建失败时调用该方法，使用户可以再次参与
     * 秒杀，并将 Redis 库存恢复一份。
     *
     * @param voucherOrder 需要补偿的订单
     */
    @Override
    public void cancelReservation(VoucherOrder voucherOrder) {
        if (getById(voucherOrder.getId()) != null) {
            markReservation(voucherOrder.getId(), "SUCCEEDED");
            return;
        }
        compensateReservation(voucherOrder.getVoucherId(), voucherOrder.getUserId(),
                voucherOrder.getId());
    }

    @Override
    public Result queryOrderStatus(Long orderId) {
        VoucherOrder persisted = getById(orderId);
        if (persisted != null) {
            assertOrderOwner(persisted.getUserId());
            return Result.ok(new VoucherOrderStatusDTO(orderId, "SUCCEEDED"));
        }
        Map<Object, Object> reservation = stringRedisTemplate.opsForHash().entries(
                RedisConstants.SECKILL_RESERVATION_KEY + orderId);
        if (reservation.isEmpty()) {
            return Result.notFound("订单不存在");
        }
        assertOrderOwner(Long.valueOf(String.valueOf(reservation.get("userId"))));
        String state = String.valueOf(reservation.get("status"));
        String publicState = "FAILED".equals(state) ? "FAILED" : "PENDING";
        return Result.ok(new VoucherOrderStatusDTO(orderId, publicState));
    }

    @Override
    public void republishPendingOrder(Long orderId) {
        Boolean locked = stringRedisTemplate.opsForValue().setIfAbsent(
                "seckill:reconcile:lock:" + orderId, "1", 30, TimeUnit.SECONDS);
        if (!Boolean.TRUE.equals(locked)) {
            return;
        }
        Map<Object, Object> reservation = stringRedisTemplate.opsForHash().entries(
                RedisConstants.SECKILL_RESERVATION_KEY + orderId);
        if (reservation.isEmpty()) {
            stringRedisTemplate.opsForZSet().remove(RedisConstants.SECKILL_PENDING_KEY,
                    orderId.toString());
            return;
        }
        if (getById(orderId) != null) {
            markReservation(orderId, "SUCCEEDED");
            return;
        }
        String status = String.valueOf(reservation.get("status"));
        if (!"PENDING".equals(status) && !"PUBLISHED".equals(status)) {
            stringRedisTemplate.opsForZSet().remove(RedisConstants.SECKILL_PENDING_KEY,
                    orderId.toString());
            return;
        }
        long attempts = parseLong(reservation.get("publishAttempts"));
        if (attempts >= 5L) {
            VoucherOrder exhausted = new VoucherOrder()
                    .setId(orderId)
                    .setVoucherId(Long.valueOf(String.valueOf(reservation.get("voucherId"))))
                    .setUserId(Long.valueOf(String.valueOf(reservation.get("userId"))));
            cancelReservation(exhausted);
            return;
        }
        stringRedisTemplate.opsForHash().increment(
                RedisConstants.SECKILL_RESERVATION_KEY + orderId, "publishAttempts", 1L);
        VoucherOrder order = new VoucherOrder()
                .setId(orderId)
                .setVoucherId(Long.valueOf(String.valueOf(reservation.get("voucherId"))))
                .setUserId(Long.valueOf(String.valueOf(reservation.get("userId"))));
        publishReservation(order);
    }

    /**
     * 原子恢复 Redis 库存和用户购买资格。
     * <p>
     * 不能在 Java 中先 SREM 再 INCR，因为两个命令之间发生异常会导致状态不一致。
     * Lua 脚本将二者组合成一次原子操作，并以 SREM 的结果判断是否需要恢复库存，
     * 从而确保重复补偿不会多加库存。
     *
     * @param voucherId 优惠券 ID
     * @param userId    用户 ID
     */
    private void compensateReservation(Long voucherId, Long userId, Long orderId) {
        stringRedisTemplate.execute(
                SECKILL_ROLLBACK_SCRIPT,
                Collections.emptyList(),
                voucherId.toString(),
                userId.toString(),
                orderId.toString(),
                String.valueOf(System.currentTimeMillis())
        );
    }

    private void markReservation(Long orderId, String status) {
        String key = RedisConstants.SECKILL_RESERVATION_KEY + orderId;
        stringRedisTemplate.opsForHash().put(key, "status", status);
        stringRedisTemplate.opsForHash().put(key, "updatedAt",
                String.valueOf(System.currentTimeMillis()));
        stringRedisTemplate.expire(key, 1, TimeUnit.DAYS);
        if ("SUCCEEDED".equals(status) || "FAILED".equals(status)) {
            stringRedisTemplate.opsForZSet().remove(RedisConstants.SECKILL_PENDING_KEY,
                    orderId.toString());
        } else {
            stringRedisTemplate.opsForZSet().add(
                    RedisConstants.SECKILL_PENDING_KEY,
                    orderId.toString(),
                    System.currentTimeMillis());
        }
    }

    private long parseLong(Object value) {
        if (value == null) {
            return 0L;
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException ignored) {
            return 0L;
        }
    }

    private void assertOrderOwner(Long ownerId) {
        if (!ownerId.equals(UserHolder.getUser().getId())) {
            throw new SecurityException("无权查看该订单");
        }
    }
}
