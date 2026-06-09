package com.hmdp.listener;

import cn.hutool.json.JSONUtil;
import com.hmdp.entity.VoucherOrder;
import com.hmdp.service.IVoucherOrderService;
import com.rabbitmq.client.Channel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.nio.charset.StandardCharsets;

@Slf4j
@Component
public class SeckillVoucherListener {

    @Resource
    private IVoucherOrderService voucherOrderService;

    @RabbitListener(queues = "QA")
    public void handleOrder(Message message, Channel channel) throws Exception {
        long deliveryTag = message.getMessageProperties().getDeliveryTag();
        try {
            String body = new String(message.getBody(), StandardCharsets.UTF_8);
            VoucherOrder voucherOrder = JSONUtil.toBean(body, VoucherOrder.class);
            voucherOrderService.createVoucherOrder(voucherOrder);
            channel.basicAck(deliveryTag, false);
        } catch (Exception e) {
            log.error("Failed to create voucher order, message routed to dead-letter queue", e);
            channel.basicReject(deliveryTag, false);
        }
    }

    @RabbitListener(queues = "QD")
    public void handleDeadLetter(Message message, Channel channel) throws Exception {
        long deliveryTag = message.getMessageProperties().getDeliveryTag();
        String body = new String(message.getBody(), StandardCharsets.UTF_8);
        try {
            VoucherOrder voucherOrder = JSONUtil.toBean(body, VoucherOrder.class);
            voucherOrderService.cancelReservation(voucherOrder);
            log.error("Voucher order entered dead-letter queue and reservation was rolled back: {}",
                    body);
            channel.basicAck(deliveryTag, false);
        } catch (Exception e) {
            log.error("Failed to compensate dead-letter voucher order: {}", body, e);
            channel.basicNack(deliveryTag, false, true);
        }
    }
}
