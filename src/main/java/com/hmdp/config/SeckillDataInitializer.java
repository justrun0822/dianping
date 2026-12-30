package com.hmdp.config;

import com.hmdp.entity.SeckillVoucher;
import com.hmdp.entity.VoucherOrder;
import com.hmdp.service.ISeckillVoucherService;
import com.hmdp.service.IVoucherOrderService;
import com.hmdp.utils.RedisConstants;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
@Order(1)
@RequiredArgsConstructor
public class SeckillDataInitializer implements ApplicationRunner {
    private final ISeckillVoucherService seckillVoucherService;
    private final IVoucherOrderService voucherOrderService;
    private final StringRedisTemplate stringRedisTemplate;

    @Override
    public void run(ApplicationArguments args) {
        List<SeckillVoucher> vouchers = seckillVoucherService.list();
        for (SeckillVoucher voucher : vouchers) {
            if (voucher.getVoucherId() == null || voucher.getStock() == null) {
                continue;
            }
            stringRedisTemplate.opsForValue().setIfAbsent(
                    RedisConstants.SECKILL_STOCK_KEY + voucher.getVoucherId(),
                    voucher.getStock().toString());
            if (voucher.getBeginTime() != null && voucher.getEndTime() != null) {
                long beginMillis = voucher.getBeginTime().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
                long endMillis = voucher.getEndTime().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
                stringRedisTemplate.opsForHash().putAll(
                        RedisConstants.SECKILL_WINDOW_KEY + voucher.getVoucherId(),
                        Map.of(
                                "beginTime", String.valueOf(beginMillis),
                                "endTime", String.valueOf(endMillis)));
            }
        }

        // 使用字符串列名并按主键游标分页，避免全表一次性加载与遗漏 id 字段导致空指针。
        long lastId = 0L;
        final int batchSize = 1000;
        int initializedOrders = 0;
        while (true) {
            List<VoucherOrder> batch = voucherOrderService.query()
                    .select("id", "user_id", "voucher_id")
                    .gt("id", lastId)
                    .orderByAsc("id")
                    .last("limit " + batchSize)
                    .list();
            if (batch == null || batch.isEmpty()) {
                break;
            }
            for (VoucherOrder order : batch) {
                if (order.getId() == null || order.getUserId() == null || order.getVoucherId() == null) {
                    continue;
                }
                stringRedisTemplate.opsForHash().put(
                        RedisConstants.SECKILL_ORDER_MAP_KEY + order.getVoucherId(),
                        order.getUserId().toString(),
                        order.getId().toString());
                initializedOrders++;
            }
            Long batchLastId = batch.get(batch.size() - 1).getId();
            if (batchLastId == null || batch.size() < batchSize) {
                break;
            }
            lastId = batchLastId;
        }
        log.info("Initialized {} seckill stocks and {} order qualifications",
                vouchers.size(), initializedOrders);
    }
}
