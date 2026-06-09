package com.hmdp.service.impl;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.dto.Result;
import com.hmdp.entity.VoucherOrder;
import com.hmdp.mapper.VoucherOrderMapper;
import com.hmdp.service.ISeckillVoucherService;
import com.hmdp.service.IVoucherOrderService;
import com.hmdp.utils.DistributedLockManager;
import com.hmdp.utils.RedisIdWorker;
import com.hmdp.utils.UserHolder;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.util.Collections;
import java.util.concurrent.TimeUnit;

/**
 * 优惠券秒杀订单服务。
 *
 * <p>整个下单流程被拆成两个阶段：</p>
 * <ol>
 *     <li>请求阶段：在 Redis 中校验库存和“一人一单”，预扣库存后发送 RabbitMQ 消息，
 *     尽快向客户端返回订单号。</li>
 *     <li>消费阶段：RabbitMQ 消费者调用 {@link #createVoucherOrder(VoucherOrder)}，
 *     在数据库事务中扣减 MySQL 库存并保存订单。</li>
 * </ol>
 *
 * <p>Redis 负责承接高并发流量，MySQL 保存最终订单事实；RabbitMQ 将请求处理与数据库
 * 写入解耦。消息发送失败或最终进入死信队列时，通过补偿脚本恢复 Redis 预扣库存和
 * 用户购买资格。</p>
 */
@Slf4j
@Service
public class VoucherOrderServiceImpl
        extends ServiceImpl<VoucherOrderMapper, VoucherOrder>
        implements IVoucherOrderService {

    /**
     * 秒杀资格校验及 Redis 库存预扣脚本。
     *
     * <p>脚本在 Redis 内一次性完成以下操作，避免多个 Redis 命令之间被其他请求插入：</p>
     * <ul>
     *     <li>确认秒杀库存 Key 已初始化且库存大于 0；</li>
     *     <li>确认当前用户没有购买过该优惠券；</li>
     *     <li>扣减 Redis 库存，并将用户 ID 加入已购用户集合。</li>
     * </ul>
     */
    private static final DefaultRedisScript<Long> SECKILL_SCRIPT;

    /**
     * Redis 预扣记录补偿脚本。
     *
     * <p>只有从已购用户集合中成功删除用户时才恢复一份库存，因此重复执行补偿不会
     * 重复增加库存，具备幂等性。</p>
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

    @Resource
    private ISeckillVoucherService seckillVoucherService;

    @Resource
    private RabbitTemplate rabbitTemplate;

    @Resource
    private RedisIdWorker redisIdWorker;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private DistributedLockManager distributedLockManager;

    /**
     * 接收秒杀请求并异步创建订单。
     *
     * <p>该方法运行在 HTTP 请求线程中，只完成 Redis 资格判断、库存预扣和消息发送，
     * 不直接写 MySQL。这样可以缩短接口响应时间，并利用 RabbitMQ 削峰。</p>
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
        Long result = stringRedisTemplate.execute(
                SECKILL_SCRIPT,
                Collections.emptyList(),
                voucherId.toString(),
                userId.toString(),
                String.valueOf(orderId)
        );

        /*
         * 脚本返回码约定：
         *  0：预扣成功，可以发送订单消息；
         *  1：Redis 库存不足；
         *  2：用户已存在于该优惠券的已购集合中；
         * -1：库存 Key 不存在，通常表示秒杀库存尚未初始化。
         *
         * execute() 理论上也可能因 Redis 异常返回 null，这里统一按未知失败处理。
         */
        int code = result == null ? -1 : result.intValue();

        if (code != 0) {
            if (code == 1) {
                return Result.fail("库存不足");
            }
            if (code == 2) {
                return Result.fail("不能重复下单");
            }
            return Result.fail("秒杀库存尚未初始化");
        }

        // 构造消息中的最小订单数据。消费端会使用这些字段完成数据库扣库存和订单落库。
        VoucherOrder order = new VoucherOrder()
                .setId(orderId)
                .setUserId(userId)
                .setVoucherId(voucherId);
        try {
            /*
             * CorrelationData 使用订单 ID 作为消息关联标识，用于跟踪该条消息是否被
             * RabbitMQ Broker 确认。Confirm 只说明消息是否被 Broker 接收，并不代表
             * 消费者已经成功创建数据库订单。
             */
            CorrelationData correlationData = new CorrelationData(String.valueOf(orderId));
            correlationData.getFuture().addCallback(
                    confirm -> {
                        /*
                         * nack 表示 Broker 未接收消息；returnedMessage 表示消息到达交换机
                         * 后无法根据路由键进入目标队列。两种情况都需要撤销 Redis 预扣。
                         */
                        if (!confirm.isAck() || correlationData.getReturnedMessage() != null) {
                            compensateReservation(voucherId, userId);
                            log.error("RabbitMQ rejected voucher order, orderId={}, cause={}",
                                    orderId, confirm.getReason());
                        }
                    },
                    failure -> {
                        // Confirm 流程本身异常时，同样执行幂等补偿。
                        compensateReservation(voucherId, userId);
                        log.error("RabbitMQ confirm failed, orderId={}", orderId, failure);
                    });

            // X 为秒杀交换机，XA 为路由键；订单对象序列化为 JSON 后发送。
            rabbitTemplate.convertAndSend(
                    "X", "XA", JSONUtil.toJsonStr(order), correlationData);

            /*
             * 此时只代表 Redis 预扣成功且发送方法未同步抛错，订单仍可能正在队列中等待
             * 消费。因此这里返回的是“已受理”的订单号，而不是数据库落库完成的证明。
             */
            return Result.ok(orderId);
        } catch (RuntimeException e) {
            // convertAndSend 同步抛出异常时，消息未能正常发送，立即恢复 Redis 预扣记录。
            compensateReservation(voucherId, userId);
            log.error("Failed to publish voucher order, reservation compensated, orderId={}",
                    orderId, e);
            throw e;
        }
    }

    /**
     * 消费秒杀消息并创建数据库订单。
     *
     * <p>该方法由 RabbitMQ 监听器通过 Spring Bean 调用，因此 {@link Transactional}
     * 事务代理能够生效。数据库库存扣减和订单保存处于同一个事务中：任一步骤抛出
     * 运行时异常，二者都会回滚。</p>
     *
     * <p>方法同时使用订单 ID 幂等校验、用户与优惠券维度的业务幂等校验、数据库
     * 条件更新以及分布式锁，分别应对消息重复投递、重复下单和并发超卖。</p>
     *
     * @param voucherOrder RabbitMQ 消息反序列化得到的订单
     */
    @Override
    @Transactional
    public void createVoucherOrder(VoucherOrder voucherOrder) {
        /*
         * 锁粒度为“用户 + 优惠券”。同一用户购买不同优惠券互不阻塞，不同用户购买
         * 同一优惠券也可并发执行；只有同一用户对同一优惠券的重复消息会被串行化。
         */
        String lockName = "lock:order:"
                + voucherOrder.getUserId() + ":" + voucherOrder.getVoucherId();

        /*
         * DistributedLockManager 在单 Redis 节点时返回普通 RLock；配置多个独立
         * Redis 节点时返回 RedissonMultiLock。调用方不需要感知具体锁实现。
         */
        RLock lock = distributedLockManager.getLock(lockName);
        boolean locked = false;
        try {
            /*
             * 最多等待 1 秒获取锁。这里没有显式指定 leaseTime，锁成功后 Redisson
             * Watchdog 会为锁自动续期，直至当前线程主动 unlock。
             */
            locked = lock.tryLock(1, TimeUnit.SECONDS);
            if (!locked) {
                // 抛出异常交给消息监听器处理；当前监听器会拒绝消息并路由到死信队列。
                throw new IllegalStateException("Order is being processed");
            }

            /*
             * 第一层幂等：以订单主键检查消息是否已处理。
             * RabbitMQ 可能重复投递同一条消息，若订单 ID 已存在则直接返回，避免
             * 重复扣减数据库库存。数据库主键约束仍是最后一道并发兜底。
             */
            if (getById(voucherOrder.getId()) != null) {
                return;
            }

            /*
             * 第二层幂等：“一人一单”业务检查。
             * 即便不同消息携带了不同订单 ID，只要 user_id 与 voucher_id 相同，
             * 也不会再次下单。项目还应由 (user_id, voucher_id) 唯一索引最终兜底。
             */
            int existingOrders = query()
                    .eq("user_id", voucherOrder.getUserId())
                    .eq("voucher_id", voucherOrder.getVoucherId())
                    .count();
            if (existingOrders > 0) {
                return;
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
            boolean stockUpdated = seckillVoucherService.update()
                    .setSql("stock = stock - 1")
                    .eq("voucher_id", voucherOrder.getVoucherId())
                    .gt("stock", 0)
                    .update();
            if (!stockUpdated) {
                // 抛出运行时异常，使当前数据库事务回滚并进入消息异常处理流程。
                throw new IllegalStateException("Database stock is insufficient");
            }

            /*
             * 库存扣减成功后保存订单。若 INSERT 失败，则抛出异常使前面的库存扣减
             * 一并回滚，保证“扣库存”和“创建订单”的数据库事务一致性。
             */
            if (!save(voucherOrder)) {
                throw new IllegalStateException("Failed to persist voucher order");
            }
        } catch (InterruptedException e) {
            // 恢复中断标记，避免上层代码无法感知线程曾被中断。
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while acquiring order lock", e);
        } finally {
            /*
             * 仅在当前线程确实持有锁时解锁：
             * 1. locked 防止获取锁失败后误解锁；
             * 2. isHeldByCurrentThread 防止释放其他线程持有的锁。
             *
             * 注意：@Transactional 由方法外层的 Spring 代理控制，事务通常在本方法
             * 返回后才真正提交，所以这里的 unlock 会略早于事务提交。若要严格保证
             * “提交后再解锁”，应通过事务同步回调释放锁，或将锁放在事务代理外层。
             * 这里仅说明当前代码的真实边界，不改变原有实现。
             */
            if (locked && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    /**
     * 订单消息处理入口。
     *
     * <p>当前 RabbitMQ 监听器直接调用 {@link #createVoucherOrder(VoucherOrder)}，
     * 该方法作为语义化包装暂未进入实际调用链。</p>
     *
     * @param voucherOrder 待处理订单
     */
    @Override
    public void handleVoucherOrder(VoucherOrder voucherOrder) {
        createVoucherOrder(voucherOrder);
    }

    /**
     * 取消 Redis 中的秒杀预占。
     *
     * <p>死信队列消费者在数据库订单最终创建失败时调用该方法，使用户可以再次参与
     * 秒杀，并将 Redis 库存恢复一份。</p>
     *
     * @param voucherOrder 需要补偿的订单
     */
    @Override
    public void cancelReservation(VoucherOrder voucherOrder) {
        compensateReservation(voucherOrder.getVoucherId(), voucherOrder.getUserId());
    }

    /**
     * 原子恢复 Redis 库存和用户购买资格。
     *
     * <p>不能在 Java 中先 SREM 再 INCR，因为两个命令之间发生异常会导致状态不一致。
     * Lua 脚本将二者组合成一次原子操作，并以 SREM 的结果判断是否需要恢复库存，
     * 从而确保重复补偿不会多加库存。</p>
     *
     * @param voucherId 优惠券 ID
     * @param userId 用户 ID
     */
    private void compensateReservation(Long voucherId, Long userId) {
        stringRedisTemplate.execute(
                SECKILL_ROLLBACK_SCRIPT,
                Collections.emptyList(),
                voucherId.toString(),
                userId.toString()
        );
    }
}
