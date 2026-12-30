package com.hmdp.service.impl;

import com.hmdp.dto.Result;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.SeckillVoucher;
import com.hmdp.entity.VoucherOrder;
import com.hmdp.service.ISeckillVoucherService;
import com.hmdp.utils.DistributedLockManager;
import com.hmdp.utils.RedisConstants;
import com.hmdp.utils.RedisIdWorker;
import com.hmdp.utils.UserHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.redisson.api.RLock;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class VoucherOrderServiceImplTest {

    @AfterEach
    void clearUser() {
        UserHolder.removeUser();
    }

    @Test
    @SuppressWarnings("unchecked")
    void lockWrapsTransactionSoUnlockHappensAfterTransactionCompletes() throws Exception {
        Method method = VoucherOrderServiceImpl.class
                .getMethod("createVoucherOrder", VoucherOrder.class);
        assertNull(method.getAnnotation(Transactional.class));

        ISeckillVoucherService seckillVoucherService = mock(ISeckillVoucherService.class);
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        RedisIdWorker idWorker = mock(RedisIdWorker.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        HashOperations<String, Object, Object> hashes = mock(HashOperations.class);
        ZSetOperations<String, String> zSet = mock(ZSetOperations.class);
        when(redis.opsForHash()).thenReturn(hashes);
        when(redis.opsForZSet()).thenReturn(zSet);

        DistributedLockManager lockManager = mock(DistributedLockManager.class);
        RLock lock = mock(RLock.class);
        when(lockManager.getLock("lock:order:22:33")).thenReturn(lock);
        when(lock.tryLock(2, TimeUnit.SECONDS)).thenReturn(true);
        when(lock.isHeldByCurrentThread()).thenReturn(true);

        TransactionTemplate txTemplate = mock(TransactionTemplate.class);
        doAnswer(invocation -> {
            Consumer<Object> action = invocation.getArgument(0);
            action.accept(null);
            return null;
        }).when(txTemplate).executeWithoutResult(any());

        VoucherOrderServiceImpl service = spy(new VoucherOrderServiceImpl(
                seckillVoucherService, rabbitTemplate, idWorker, redis, lockManager, txTemplate));
        VoucherOrder order = new VoucherOrder().setId(11L).setVoucherId(22L).setUserId(33L);
        doReturn(order).when(service).getById(11L);

        service.createVoucherOrder(order);

        InOrder orderVerifier = inOrder(lock, txTemplate);
        orderVerifier.verify(lock).tryLock(2, TimeUnit.SECONDS);
        orderVerifier.verify(txTemplate).executeWithoutResult(any());
        orderVerifier.verify(lock).unlock();
    }

    @Test
    @SuppressWarnings("unchecked")
    void seckillReturns64BitOrderIdAsStringAndLazyLoadsWindow() {
        UserDTO user = new UserDTO();
        user.setId(33L);
        UserHolder.saveUser(user);

        ISeckillVoucherService seckillVoucherService = mock(ISeckillVoucherService.class);
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        RedisIdWorker idWorker = mock(RedisIdWorker.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        HashOperations<String, Object, Object> hashes = mock(HashOperations.class);
        when(redis.opsForHash()).thenReturn(hashes);
        long largeOrderId = 674_123_456_789_012_345L;
        when(idWorker.nextId("order")).thenReturn(101L, 102L, largeOrderId);

        SeckillVoucher voucher = new SeckillVoucher();
        voucher.setVoucherId(22L);
        voucher.setBeginTime(LocalDateTime.now().plusHours(1));
        voucher.setEndTime(LocalDateTime.now().plusHours(2));
        when(seckillVoucherService.getById(22L)).thenReturn(voucher);

        when(redis.execute(any(DefaultRedisScript.class), anyList(), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(-2L, 3L, 4L, 0L);

        VoucherOrderServiceImpl service = new VoucherOrderServiceImpl(
                seckillVoucherService, rabbitTemplate, idWorker, redis,
                mock(DistributedLockManager.class), mock(TransactionTemplate.class));

        Result notStarted = service.seckillVoucher(22L);
        assertFalse(Boolean.TRUE.equals(notStarted.getSuccess()));
        assertEquals("秒杀尚未开始", notStarted.getErrorMsg());
        verify(hashes).putAll(eq(RedisConstants.SECKILL_WINDOW_KEY + "22"), any(Map.class));

        Result ended = service.seckillVoucher(22L);
        assertFalse(Boolean.TRUE.equals(ended.getSuccess()));
        assertEquals("秒杀已经结束", ended.getErrorMsg());

        Result accepted = service.seckillVoucher(22L);
        assertTrue(Boolean.TRUE.equals(accepted.getSuccess()));
        assertEquals(String.valueOf(largeOrderId), accepted.getData());
    }

    @Test
    @SuppressWarnings("unchecked")
    void reconcilerSkipsBrokerConfirmedPublishedOrdersToAvoidPrematureRollback() {
        ISeckillVoucherService seckillVoucherService = mock(ISeckillVoucherService.class);
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        RedisIdWorker idWorker = mock(RedisIdWorker.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        HashOperations<String, Object, Object> hashes = mock(HashOperations.class);
        ZSetOperations<String, String> zSet = mock(ZSetOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(redis.opsForHash()).thenReturn(hashes);
        when(redis.opsForZSet()).thenReturn(zSet);
        when(values.setIfAbsent(anyString(), anyString(), anyLong(), any(TimeUnit.class))).thenReturn(true);
        when(hashes.entries(RedisConstants.SECKILL_RESERVATION_KEY + "501")).thenReturn(Map.of(
                "status", "PUBLISHED",
                "publishAttempts", "5",
                "voucherId", "22",
                "userId", "33"));

        VoucherOrderServiceImpl service = spy(new VoucherOrderServiceImpl(
                seckillVoucherService, rabbitTemplate, idWorker, redis,
                mock(DistributedLockManager.class), mock(TransactionTemplate.class)));
        doReturn(null).when(service).getById(501L);

        service.republishPendingOrder(501L);

        verify(zSet).remove(RedisConstants.SECKILL_PENDING_KEY, "501");
        verify(redis, never()).execute(any(DefaultRedisScript.class), anyList(), anyString(), anyString(), anyString(), anyString());
    }
}
