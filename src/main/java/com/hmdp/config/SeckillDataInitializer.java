package com.hmdp.config;

import com.hmdp.entity.SeckillVoucher;
import com.hmdp.entity.Voucher;
import com.hmdp.entity.VoucherOrder;
import com.hmdp.mapper.VoucherMapper;
import com.hmdp.service.ISeckillVoucherService;
import com.hmdp.service.IVoucherOrderService;
import com.hmdp.utils.RedisConstants;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Component
@Order(1)
public class SeckillDataInitializer implements ApplicationRunner {
    private final ISeckillVoucherService seckillVoucherService;
    private final IVoucherOrderService voucherOrderService;
    private final VoucherMapper voucherMapper;
    private final StringRedisTemplate stringRedisTemplate;

    public SeckillDataInitializer(
            ISeckillVoucherService seckillVoucherService,
            IVoucherOrderService voucherOrderService,
            StringRedisTemplate stringRedisTemplate) {
        this(seckillVoucherService, voucherOrderService, null, stringRedisTemplate);
    }

    @Autowired
    public SeckillDataInitializer(
            ISeckillVoucherService seckillVoucherService,
            IVoucherOrderService voucherOrderService,
            VoucherMapper voucherMapper,
            StringRedisTemplate stringRedisTemplate) {
        this.seckillVoucherService = seckillVoucherService;
        this.voucherOrderService = voucherOrderService;
        this.voucherMapper = voucherMapper;
        this.stringRedisTemplate = stringRedisTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<SeckillVoucher> vouchers = seckillVoucherService.list();
        Set<Long> voucherIds = vouchers.stream()
                .map(SeckillVoucher::getVoucherId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());
        Map<Long, Integer> voucherStatuses = (voucherMapper == null || voucherIds.isEmpty())
                ? Map.of()
                : voucherMapper.selectByIds(voucherIds).stream()
                        .collect(Collectors.toMap(
                                Voucher::getId,
                                v -> v.getStatus() == null ? 1 : v.getStatus(),
                                (a, b) -> a));

        int initializedStocks = 0;
        for (SeckillVoucher voucher : vouchers) {
            if (voucher.getVoucherId() == null || voucher.getStock() == null) {
                continue;
            }
            Integer status = voucherStatuses.get(voucher.getVoucherId());
            if (voucherMapper != null && !Integer.valueOf(1).equals(status)) {
                stringRedisTemplate.delete(List.of(
                        RedisConstants.SECKILL_STOCK_KEY + voucher.getVoucherId(),
                        RedisConstants.SECKILL_WINDOW_KEY + voucher.getVoucherId()));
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
            initializedStocks++;
        }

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
        log.info("Initialized {} active seckill stocks and {} order qualifications",
                initializedStocks, initializedOrders);
    }
}
