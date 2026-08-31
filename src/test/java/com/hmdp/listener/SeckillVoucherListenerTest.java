package com.hmdp.listener;

import cn.hutool.json.JSONUtil;
import com.hmdp.config.BusinessMetrics;
import com.hmdp.entity.VoucherOrder;
import com.hmdp.exception.LockBusyException;
import com.hmdp.exception.PermanentOrderException;
import com.hmdp.service.IVoucherOrderService;
import com.rabbitmq.client.Channel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;

import java.nio.charset.StandardCharsets;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class SeckillVoucherListenerTest {

    private IVoucherOrderService orderService;
    private BusinessMetrics metrics;
    private Channel channel;
    private SeckillVoucherListener listener;
    private VoucherOrder order;
    private Message message;

    @BeforeEach
    void setUp() {
        orderService = mock(IVoucherOrderService.class);
        metrics = mock(BusinessMetrics.class);
        channel = mock(Channel.class);
        listener = new SeckillVoucherListener(orderService, metrics);
        order = new VoucherOrder().setId(11L).setVoucherId(22L).setUserId(33L);
        MessageProperties properties = new MessageProperties();
        properties.setDeliveryTag(44L);
        message = new Message(
                JSONUtil.toJsonStr(order).getBytes(StandardCharsets.UTF_8), properties);
    }

    @Test
    void lockCompetitionIsRequeuedWithoutCompensation() throws Exception {
        doThrow(new LockBusyException("busy"))
                .when(orderService).createVoucherOrder(order);

        listener.handleOrder(message, channel);

        verify(channel).basicNack(44L, false, true);
        verify(orderService, never()).cancelReservation(order);
        verify(metrics).seckillLockBusy();
    }

    @Test
    void permanentFailureIsRoutedToDlqBeforeCompensation() throws Exception {
        doThrow(new PermanentOrderException("invalid"))
                .when(orderService).createVoucherOrder(order);

        listener.handleOrder(message, channel);

        verify(channel).basicReject(44L, false);
        verify(orderService, never()).cancelReservation(order);
    }

    @Test
    void dlqConsumerCompensatesThenAcknowledges() throws Exception {
        listener.handleDeadLetter(message, channel);

        verify(orderService).cancelReservation(order);
        verify(metrics).mqDeadLetter();
        verify(metrics).seckillCompensation();
        verify(channel).basicAck(44L, false);
    }
}
