package com.hmdp.config;

import com.hmdp.service.IVoucherOrderService;
import com.hmdp.utils.RedisConstants;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Set;

@Slf4j
@Component
public class SeckillReservationReconciler {

    private final StringRedisTemplate redisTemplate;
    private final IVoucherOrderService voucherOrderService;

    public SeckillReservationReconciler(StringRedisTemplate redisTemplate,
                                         IVoucherOrderService voucherOrderService) {
        this.redisTemplate = redisTemplate;
        this.voucherOrderService = voucherOrderService;
    }

    @Scheduled(fixedDelayString = "${hmdp.seckill.reconcile-interval-ms:10000}")
    public void reconcile() {
        long deadline = System.currentTimeMillis() - 30_000L;
        Set<String> pending = redisTemplate.opsForZSet().rangeByScore(
                RedisConstants.SECKILL_PENDING_KEY, 0, deadline, 0, 100);
        if (pending == null || pending.isEmpty()) {
            return;
        }
        for (String orderId : pending) {
            try {
                voucherOrderService.republishPendingOrder(Long.valueOf(orderId));
            } catch (RuntimeException e) {
                log.error("Failed to reconcile seckill reservation, orderId={}", orderId, e);
            }
        }
    }
}
