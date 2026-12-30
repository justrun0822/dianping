package com.hmdp.listener;

import cn.hutool.json.JSONUtil;
import com.hmdp.config.BusinessMetrics;
import com.hmdp.entity.VoucherOrder;
import com.hmdp.exception.LockBusyException;
import com.hmdp.exception.PermanentOrderException;
import com.hmdp.service.IVoucherOrderService;
import com.rabbitmq.client.Channel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.retry.support.RetryTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

@Slf4j
@Component
public class SeckillVoucherListener {

    private static final RetryTemplate RETRY_TEMPLATE = RetryTemplate.builder()
            .maxAttempts(3)
            .exponentialBackoff(100, 2, 1000)
            .notRetryOn(PermanentOrderException.class)
            .notRetryOn(LockBusyException.class)
            .build();

    private final IVoucherOrderService voucherOrderService;
    private final BusinessMetrics metrics;
    private final long lockBusyBackoffMs;

    public SeckillVoucherListener(IVoucherOrderService voucherOrderService, BusinessMetrics metrics) {
        this(voucherOrderService, metrics, 50L);
    }

    @Autowired
    public SeckillVoucherListener(
            IVoucherOrderService voucherOrderService,
            BusinessMetrics metrics,
            @Value("${hmdp.seckill.lock-busy-backoff-ms:50}") long lockBusyBackoffMs) {
        this.voucherOrderService = voucherOrderService;
        this.metrics = metrics;
        this.lockBusyBackoffMs = Math.max(0L, lockBusyBackoffMs);
    }

    @RabbitListener(queues = "QA")
    public void handleOrder(Message message, Channel channel) throws Exception {
        long deliveryTag = message.getMessageProperties().getDeliveryTag();
        String body = new String(message.getBody(), StandardCharsets.UTF_8);
        VoucherOrder voucherOrder = parseValidOrder(body);
        if (voucherOrder == null) {
            log.error("Malformed voucher order message discarded: {}", body);
            channel.basicReject(deliveryTag, false);
            return;
        }
        try {
            RETRY_TEMPLATE.execute(context -> {
                voucherOrderService.createVoucherOrder(voucherOrder);
                return null;
            });
            channel.basicAck(deliveryTag, false);
        } catch (LockBusyException e) {
            metrics.seckillLockBusy();
            log.info("Voucher-order lock is busy; backing off {}ms before requeue", lockBusyBackoffMs);
            if (lockBusyBackoffMs > 0L) {
                LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(lockBusyBackoffMs));
            }
            channel.basicNack(deliveryTag, false, true);
        } catch (PermanentOrderException e) {
            log.warn("Voucher order permanently rejected; routing to dead-letter queue, orderId={}",
                    voucherOrder.getId());
            channel.basicReject(deliveryTag, false);
        } catch (Exception e) {
            metrics.mqRetryExhausted();
            log.error("Failed after 3 attempts; voucher order routed to dead-letter queue", e);
            channel.basicReject(deliveryTag, false);
        }
    }

    @RabbitListener(queues = "QD")
    public void handleDeadLetter(Message message, Channel channel) throws Exception {
        long deliveryTag = message.getMessageProperties().getDeliveryTag();
        String body = new String(message.getBody(), StandardCharsets.UTF_8);
        VoucherOrder voucherOrder = parseValidOrder(body);
        if (voucherOrder == null) {
            metrics.mqDeadLetter();
            log.error("Poison dead-letter message discarded without requeue: {}", body);
            channel.basicAck(deliveryTag, false);
            return;
        }
        try {
            voucherOrderService.cancelReservation(voucherOrder);
            metrics.mqDeadLetter();
            metrics.seckillCompensation();
            log.error("Voucher order entered dead-letter queue and reservation was rolled back: {}",
                    body);
            channel.basicAck(deliveryTag, false);
        } catch (Exception e) {
            log.error("Failed to compensate dead-letter voucher order: {}", body, e);
            if (lockBusyBackoffMs > 0L) {
                LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(Math.max(200L, lockBusyBackoffMs)));
            }
            boolean alreadyRedelivered = Boolean.TRUE.equals(message.getMessageProperties().isRedelivered());
            channel.basicNack(deliveryTag, false, !alreadyRedelivered);
        }
    }

    private VoucherOrder parseValidOrder(String body) {
        if (body == null || body.isBlank()) {
            return null;
        }
        try {
            VoucherOrder order = JSONUtil.toBean(body, VoucherOrder.class);
            if (order == null || order.getId() == null
                    || order.getVoucherId() == null || order.getUserId() == null) {
                return null;
            }
            return order;
        } catch (RuntimeException e) {
            return null;
        }
    }
}
