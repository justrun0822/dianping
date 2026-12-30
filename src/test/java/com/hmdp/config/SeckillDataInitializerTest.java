package com.hmdp.config;

import com.baomidou.mybatisplus.extension.conditions.query.QueryChainWrapper;
import com.hmdp.entity.SeckillVoucher;
import com.hmdp.entity.VoucherOrder;
import com.hmdp.service.ISeckillVoucherService;
import com.hmdp.service.IVoucherOrderService;
import com.hmdp.utils.RedisConstants;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SeckillDataInitializerTest {

    @Test
    @SuppressWarnings("unchecked")
    void initializesStocksWindowsAndSelectsOrderIdForExistingOrders() {
        ISeckillVoucherService seckillVoucherService = mock(ISeckillVoucherService.class);
        IVoucherOrderService voucherOrderService = mock(IVoucherOrderService.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        HashOperations<String, Object, Object> hashes = mock(HashOperations.class);
        QueryChainWrapper<VoucherOrder> queryChain = mock(QueryChainWrapper.class);

        when(redis.opsForValue()).thenReturn(values);
        when(redis.opsForHash()).thenReturn(hashes);

        SeckillVoucher voucher = new SeckillVoucher();
        voucher.setVoucherId(10L);
        voucher.setStock(50);
        voucher.setBeginTime(LocalDateTime.of(2026, 12, 30, 10, 0));
        voucher.setEndTime(LocalDateTime.of(2026, 12, 31, 10, 0));
        when(seckillVoucherService.list()).thenReturn(List.of(voucher));

        VoucherOrder order = new VoucherOrder()
                .setId(9001L)
                .setUserId(42L)
                .setVoucherId(10L);

        when(voucherOrderService.query()).thenReturn(queryChain);
        when(queryChain.select(any(String[].class))).thenReturn(queryChain);
        when(queryChain.gt(eq("id"), any())).thenReturn(queryChain);
        when(queryChain.orderByAsc("id")).thenReturn(queryChain);
        when(queryChain.last(anyString())).thenReturn(queryChain);
        when(queryChain.list()).thenReturn(List.of(order));

        SeckillDataInitializer initializer = new SeckillDataInitializer(
                seckillVoucherService, voucherOrderService, redis);

        initializer.run(new DefaultApplicationArguments());

        verify(values).setIfAbsent(RedisConstants.SECKILL_STOCK_KEY + "10", "50");
        verify(hashes).putAll(eq(RedisConstants.SECKILL_WINDOW_KEY + "10"), any(Map.class));
        verify(queryChain).select("id", "user_id", "voucher_id");
        verify(hashes).put(RedisConstants.SECKILL_ORDER_MAP_KEY + "10", "42", "9001");
    }
}
