package com.hmdp.service.impl;

import com.hmdp.controller.VoucherController;
import com.hmdp.dto.Result;
import com.hmdp.dto.VoucherRequest;
import com.hmdp.entity.SeckillVoucher;
import com.hmdp.entity.Voucher;
import com.hmdp.service.ISeckillVoucherService;
import com.hmdp.service.IVoucherService;
import com.hmdp.utils.RedisConstants;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class VoucherServiceImplTest {

    @AfterEach
    void clearTransactionSynchronization() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void regularVoucherEndpointSavesVoucherWithoutSeckillFlow() {
        IVoucherService voucherService = mock(IVoucherService.class);
        doAnswer(invocation -> {
            Voucher saved = invocation.getArgument(0);
            saved.setId(77L);
            return true;
        }).when(voucherService).save(any(Voucher.class));

        VoucherController controller = new VoucherController(voucherService);
        VoucherRequest request = new VoucherRequest();
        request.setShopId(1L);
        request.setTitle("50元代金券");
        request.setRules("全场通用");
        request.setPayValue(4500L);
        request.setActualValue(5000L);
        request.setType(0);

        Result result = controller.addVoucher(request);

        assertTrue(Boolean.TRUE.equals(result.getSuccess()));
        assertEquals(77L, result.getData());
        ArgumentCaptor<Voucher> captor = ArgumentCaptor.forClass(Voucher.class);
        verify(voucherService).save(captor.capture());
        assertEquals(0, captor.getValue().getType());
        verify(voucherService, never()).addSeckillVoucher(any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void addSeckillVoucherValidatesFieldsAndWritesRedisAfterCommit() {
        ISeckillVoucherService seckillVoucherService = mock(ISeckillVoucherService.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        HashOperations<String, Object, Object> hashes = mock(HashOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(redis.opsForHash()).thenReturn(hashes);

        VoucherServiceImpl service = spy(new VoucherServiceImpl(seckillVoucherService, redis));
        doAnswer(invocation -> {
            Voucher v = invocation.getArgument(0);
            v.setId(88L);
            return true;
        }).when(service).save(any(Voucher.class));
        when(seckillVoucherService.save(any(SeckillVoucher.class))).thenReturn(true);

        Voucher missingStock = new Voucher();
        assertThrows(IllegalArgumentException.class, () -> service.addSeckillVoucher(missingStock));

        Voucher invalidWindow = new Voucher()
                .setStock(10)
                .setBeginTime(LocalDateTime.of(2026, 12, 31, 12, 0))
                .setEndTime(LocalDateTime.of(2026, 12, 31, 11, 0));
        assertThrows(IllegalArgumentException.class, () -> service.addSeckillVoucher(invalidWindow));

        Voucher valid = new Voucher()
                .setStock(25)
                .setBeginTime(LocalDateTime.of(2026, 12, 31, 10, 0))
                .setEndTime(LocalDateTime.of(2026, 12, 31, 12, 0));

        TransactionSynchronizationManager.initSynchronization();
        service.addSeckillVoucher(valid);

        assertEquals(1, valid.getType());
        verify(values, never()).set(anyString(), anyString());
        verify(hashes, never()).putAll(anyString(), any(Map.class));

        for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
            sync.afterCommit();
        }
        verify(values).set(RedisConstants.SECKILL_STOCK_KEY + "88", "25");
        verify(hashes).putAll(eq(RedisConstants.SECKILL_WINDOW_KEY + "88"), any(Map.class));
    }
}
