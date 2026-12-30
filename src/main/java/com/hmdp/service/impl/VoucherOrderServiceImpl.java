package com.hmdp.service.impl;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.dto.Result;
import com.hmdp.dto.VoucherOrderStatusDTO;
import com.hmdp.entity.SeckillVoucher;
import com.hmdp.entity.Voucher;
import com.hmdp.entity.VoucherOrder;
import com.hmdp.exception.LockBusyException;
import com.hmdp.exception.PermanentOrderException;
import com.hmdp.mapper.VoucherMapper;
import com.hmdp.mapper.VoucherOrderMapper;
import com.hmdp.service.ISeckillVoucherService;
import com.hmdp.service.IVoucherOrderService;
import com.hmdp.utils.DistributedLockManager;
import com.hmdp.utils.RedisConstants;
import com.hmdp.utils.RedisIdWorker;
import com.hmdp.utils.UserHolder;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class VoucherOrderServiceImpl
        extends ServiceImpl<VoucherOrderMapper, VoucherOrder>
        implements IVoucherOrderService {

    private static final long RECONCILE_RETRY_DELAY_MS = 30_000L;
    private static final DefaultRedisScript<Long> SECKILL_SCRIPT;
    private static final DefaultRedisScript<Long> SECKILL_ROLLBACK_SCRIPT;
    private static final DefaultRedisScript<Long> SECKILL_MARK_RESERVATION_SCRIPT;

    static {
        SECKILL_SCRIPT = new DefaultRedisScript<>();
        SECKILL_SCRIPT.setLocation(new ClassPathResource("seckill.lua"));
        SECKILL_SCRIPT.setResultType(Long.class);

        SECKILL_ROLLBACK_SCRIPT = new DefaultRedisScript<>();
        SECKILL_ROLLBACK_SCRIPT.setLocation(new ClassPathResource("seckillRollback.lua"));
        SECKILL_ROLLBACK_SCRIPT.setResultType(Long.class);

        SECKILL_MARK_RESERVATION_SCRIPT = new DefaultRedisScript<>();
        SECKILL_MARK_RESERVATION_SCRIPT.setLocation(new ClassPathResource("seckillMarkReservation.lua"));
        SECKILL_MARK_RESERVATION_SCRIPT.setResultType(Long.class);
    }

    private final ISeckillVoucherService seckillVoucherService;
    private final VoucherMapper voucherMapper;
    private final RabbitTemplate rabbitTemplate;
    private final RedisIdWorker redisIdWorker;
    private final StringRedisTemplate stringRedisTemplate;
    private final DistributedLockManager distributedLockManager;
    private final TransactionTemplate transactionTemplate;

    public VoucherOrderServiceImpl(
            ISeckillVoucherService seckillVoucherService,
            RabbitTemplate rabbitTemplate,
            RedisIdWorker redisIdWorker,
            StringRedisTemplate stringRedisTemplate,
            DistributedLockManager distributedLockManager,
            TransactionTemplate transactionTemplate) {
        this(seckillVoucherService, null, rabbitTemplate, redisIdWorker,
                stringRedisTemplate, distributedLockManager, transactionTemplate);
    }

    @Autowired
    public VoucherOrderServiceImpl(
            ISeckillVoucherService seckillVoucherService,
            VoucherMapper voucherMapper,
            RabbitTemplate rabbitTemplate,
            RedisIdWorker redisIdWorker,
            StringRedisTemplate stringRedisTemplate,
            DistributedLockManager distributedLockManager,
            TransactionTemplate transactionTemplate) {
        this.seckillVoucherService = seckillVoucherService;
        this.voucherMapper = voucherMapper;
        this.rabbitTemplate = rabbitTemplate;
        this.redisIdWorker = redisIdWorker;
        this.stringRedisTemplate = stringRedisTemplate;
        this.distributedLockManager = distributedLockManager;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public Result seckillVoucher(Long voucherId) {
        Long userId = UserHolder.getUser().getId();
        long orderId = redisIdWorker.nextId("order");

        long nowMillis = System.currentTimeMillis();
        Long result = executeSeckillScript(voucherId, userId, orderId, nowMillis);
        if (result != null && result.intValue() == -2) {
            if (ensureSeckillWindowLoaded(voucherId)) {
                result = executeSeckillScript(voucherId, userId, orderId, System.currentTimeMillis());
            }
        }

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

        VoucherOrder order = new VoucherOrder()
                .setId(orderId)
                .setUserId(userId)
                .setVoucherId(voucherId);
        try {
            publishReservation(order);
        } catch (RuntimeException e) {
            log.error("Initial voucher order publish failed; reservation remains pending, orderId={}",
                    orderId, e);
        }
        // Return orderId as String to avoid 64-bit IEEE-754 precision loss in JavaScript browsers.
        return Result.ok(String.valueOf(orderId));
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
        if (voucherMapper != null) {
            Voucher base = voucherMapper.selectById(voucherId);
            if (base == null || !Integer.valueOf(1).equals(base.getStatus())) {
                return false;
            }
        }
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
        CorrelationData correlationData = new CorrelationData(String.valueOf(orderId));
        correlationData.getFuture().whenComplete(
                (confirm, failure) -> {
                    if (failure != null) {
                        log.error("RabbitMQ confirm failed, orderId={}", orderId, failure);
                        return;
                    }
                    if (!confirm.isAck() || correlationData.getReturned() != null) {
                        compensateReservation(voucherId, userId, orderId);
                        log.error("RabbitMQ rejected voucher order, orderId={}, cause={}",
                                orderId, confirm.getReason());
                    } else {
                        markReservation(orderId, "PUBLISHED");
                    }
                });

        rabbitTemplate.convertAndSend(
                "X",
                "XA",
                JSONUtil.toJsonStr(order),
                message -> {
                    message.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
                    return message;
                },
                correlationData);
    }

    @Override
    public void createVoucherOrder(VoucherOrder voucherOrder) {
        RLock lock = distributedLockManager.getLock(
                "lock:order:" + voucherOrder.getVoucherId() + ":" + voucherOrder.getUserId());
        boolean locked;
        try {
            locked = lock.tryLock(2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LockBusyException("Interrupted while waiting for voucher-order lock", e);
        }
        if (!locked) {
            throw new LockBusyException("Voucher-order lock is busy");
        }
        try {
            boolean[] alreadyPersisted = new boolean[]{false};
            transactionTemplate.executeWithoutResult(
                    status -> createVoucherOrderWhileLocked(voucherOrder, status, alreadyPersisted));
            if (alreadyPersisted[0]) {
                markReservation(voucherOrder.getId(), "SUCCEEDED");
            }
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private void createVoucherOrderWhileLocked(
            VoucherOrder voucherOrder, TransactionStatus txStatus, boolean[] alreadyPersisted) {
        if (getById(voucherOrder.getId()) != null) {
            markReservation(voucherOrder.getId(), "SUCCEEDED");
            return;
        }

        if (voucherMapper != null) {
            Voucher base = voucherMapper.selectById(voucherOrder.getVoucherId());
            if (base == null || !Integer.valueOf(1).equals(base.getStatus())) {
                throw new PermanentOrderException("Voucher is inactive or removed");
            }
        }

        Long existingOrders = query()
                .eq("user_id", voucherOrder.getUserId())
                .eq("voucher_id", voucherOrder.getVoucherId())
                .count();
        if (existingOrders > 0) {
            throw new PermanentOrderException("User already owns this voucher");
        }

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

        try {
            if (!save(voucherOrder)) {
                throw new IllegalStateException("Failed to persist voucher order");
            }
        } catch (DuplicateKeyException e) {
            if (getById(voucherOrder.getId()) == null) {
                throw new PermanentOrderException("Duplicate voucher order");
            }
            // Roll back the stock decrement performed in this transaction so no phantom decrement commits.
            if (txStatus != null) {
                txStatus.setRollbackOnly();
            }
            alreadyPersisted[0] = true;
            return;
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

    @Override
    public void handleVoucherOrder(VoucherOrder voucherOrder) {
        createVoucherOrder(voucherOrder);
    }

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
        // Only reconcile unconfirmed PENDING orders; broker-confirmed PUBLISHED orders are owned by MQ + DLQ.
        if (!"PENDING".equals(status)) {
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
        // Advance score before republishing so failing entries do not head-of-line block newer ones.
        markReservation(orderId, "PENDING");
        VoucherOrder order = new VoucherOrder()
                .setId(orderId)
                .setVoucherId(Long.valueOf(String.valueOf(reservation.get("voucherId"))))
                .setUserId(Long.valueOf(String.valueOf(reservation.get("userId"))));
        publishReservation(order);
    }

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
        long now = System.currentTimeMillis();
        long nextScore = now + RECONCILE_RETRY_DELAY_MS;
        stringRedisTemplate.execute(
                SECKILL_MARK_RESERVATION_SCRIPT,
                List.of(RedisConstants.SECKILL_RESERVATION_KEY + orderId, RedisConstants.SECKILL_PENDING_KEY),
                status,
                String.valueOf(now),
                orderId.toString(),
                String.valueOf(nextScore));
    }

    private long parseLong(Object value) {
        if (value == null) {
            return 0L;
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    private void assertOrderOwner(Long ownerUserId) {
        Long currentUserId = UserHolder.getUser().getId();
        if (!ownerUserId.equals(currentUserId)) {
            throw new SecurityException("无权查看该订单状态");
        }
    }
}
