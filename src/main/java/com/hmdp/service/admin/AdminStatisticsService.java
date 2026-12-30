package com.hmdp.service.admin;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.hmdp.entity.Shop;
import com.hmdp.entity.ShopType;
import com.hmdp.entity.User;
import com.hmdp.entity.Voucher;
import com.hmdp.entity.VoucherOrder;
import com.hmdp.mapper.ShopMapper;
import com.hmdp.mapper.ShopTypeMapper;
import com.hmdp.mapper.UserMapper;
import com.hmdp.mapper.VoucherMapper;
import com.hmdp.mapper.VoucherOrderMapper;
import com.hmdp.service.UvStatisticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminStatisticsService {

    private static final DateTimeFormatter LABEL_FORMATTER = DateTimeFormatter.ofPattern("MM-dd");

    private final UserMapper userMapper;
    private final ShopMapper shopMapper;
    private final ShopTypeMapper shopTypeMapper;
    private final VoucherMapper voucherMapper;
    private final VoucherOrderMapper voucherOrderMapper;
    private final UvStatisticsService uvStatisticsService;

    public Map<String, Object> overview() {
        LocalDate today = LocalDate.now();
        LocalDateTime startOfToday = today.atStartOfDay();
        LocalDateTime startOfMonth = today.withDayOfMonth(1).atStartOfDay();

        long totalUsers = safeCount(userMapper.selectCount(null));
        long todayUsers = safeCount(userMapper.selectCount(
                new QueryWrapper<User>().ge("create_time", startOfToday)));
        long totalShops = safeCount(shopMapper.selectCount(null));
        long monthShops = safeCount(shopMapper.selectCount(
                new QueryWrapper<Shop>().ge("create_time", startOfMonth)));

        List<VoucherOrder> allOrders = voucherOrderMapper.selectList(
                new QueryWrapper<VoucherOrder>().select("id", "voucher_id", "status", "create_time"));
        Map<Long, Long> payValuesByVoucher = loadPayValues(allOrders);

        long totalOrders = allOrders.size();
        long todayOrders = 0L;
        long totalSalesFen = 0L;
        long todaySalesFen = 0L;

        for (VoucherOrder order : allOrders) {
            long amount = payValuesByVoucher.getOrDefault(order.getVoucherId(), 0L);
            boolean canceled = Integer.valueOf(4).equals(order.getStatus())
                    || Integer.valueOf(6).equals(order.getStatus());
            if (!canceled) {
                totalSalesFen += amount;
            }
            if (order.getCreateTime() != null && !order.getCreateTime().isBefore(startOfToday)) {
                todayOrders++;
                if (!canceled) {
                    todaySalesFen += amount;
                }
            }
        }

        long todayUv = uvStatisticsService.count(today);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("users", totalUsers);
        result.put("todayUsers", todayUsers);
        result.put("shops", totalShops);
        result.put("monthShops", monthShops);
        result.put("orders", totalOrders);
        result.put("todayOrders", todayOrders);
        result.put("sales", roundYuan(totalSalesFen));
        result.put("todaySales", roundYuan(todaySalesFen));
        result.put("todayUv", todayUv);
        return result;
    }

    public List<Map<String, Object>> userTrend(int days) {
        int safeDays = clampDays(days);
        LocalDate end = LocalDate.now();
        LocalDate start = end.minusDays(safeDays - 1L);

        List<User> users = userMapper.selectList(
                new QueryWrapper<User>().select("create_time").ge("create_time", start.atStartOfDay()));
        Map<LocalDate, Long> counts = new HashMap<>();
        for (User user : users) {
            if (user.getCreateTime() != null) {
                counts.merge(user.getCreateTime().toLocalDate(), 1L, Long::sum);
            }
        }

        List<Map<String, Object>> trend = new ArrayList<>(safeDays);
        for (int i = 0; i < safeDays; i++) {
            LocalDate date = start.plusDays(i);
            Map<String, Object> point = new LinkedHashMap<>();
            point.put("date", date.format(LABEL_FORMATTER));
            point.put("fullDate", date.toString());
            point.put("count", counts.getOrDefault(date, 0L));
            trend.add(point);
        }
        return trend;
    }

    public List<Map<String, Object>> orderTrend(int days) {
        int safeDays = clampDays(days);
        LocalDate end = LocalDate.now();
        LocalDate start = end.minusDays(safeDays - 1L);

        List<VoucherOrder> orders = voucherOrderMapper.selectList(
                new QueryWrapper<VoucherOrder>()
                        .select("voucher_id", "status", "create_time")
                        .ge("create_time", start.atStartOfDay()));
        Map<Long, Long> payValuesByVoucher = loadPayValues(orders);

        Map<LocalDate, Long> orderCounts = new HashMap<>();
        Map<LocalDate, Long> salesFenByDate = new HashMap<>();
        for (VoucherOrder order : orders) {
            if (order.getCreateTime() == null) {
                continue;
            }
            LocalDate date = order.getCreateTime().toLocalDate();
            orderCounts.merge(date, 1L, Long::sum);
            boolean canceled = Integer.valueOf(4).equals(order.getStatus())
                    || Integer.valueOf(6).equals(order.getStatus());
            if (!canceled) {
                long amount = payValuesByVoucher.getOrDefault(order.getVoucherId(), 0L);
                salesFenByDate.merge(date, amount, Long::sum);
            }
        }

        List<Map<String, Object>> trend = new ArrayList<>(safeDays);
        for (int i = 0; i < safeDays; i++) {
            LocalDate date = start.plusDays(i);
            Map<String, Object> point = new LinkedHashMap<>();
            point.put("date", date.format(LABEL_FORMATTER));
            point.put("fullDate", date.toString());
            point.put("orders", orderCounts.getOrDefault(date, 0L));
            point.put("sales", roundYuan(salesFenByDate.getOrDefault(date, 0L)));
            trend.add(point);
        }
        return trend;
    }

    public List<Map<String, Object>> shopTypeStats() {
        Map<Long, String> typeNames = shopTypeMapper.selectList(null).stream()
                .collect(Collectors.toMap(ShopType::getId, ShopType::getName, (a, b) -> a));
        List<Shop> shops = shopMapper.selectList(new QueryWrapper<Shop>().select("type_id"));
        Map<Long, Long> countsByType = new HashMap<>();
        for (Shop shop : shops) {
            if (shop.getTypeId() != null) {
                countsByType.merge(shop.getTypeId(), 1L, Long::sum);
            }
        }
        List<Map<String, Object>> items = new ArrayList<>();
        countsByType.entrySet().stream()
                .sorted((a, b) -> Long.compare(b.getValue(), a.getValue()))
                .forEach(entry -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("typeId", entry.getKey());
                    item.put("name", typeNames.getOrDefault(entry.getKey(), "其他"));
                    item.put("value", entry.getValue());
                    items.add(item);
                });
        return items;
    }

    public List<Map<String, Object>> voucherFunnel() {
        long activeVouchers = safeCount(voucherMapper.selectCount(
                new QueryWrapper<Voucher>().eq("status", 1)));
        long totalOrders = safeCount(voucherOrderMapper.selectCount(null));
        long paidOrders = safeCount(voucherOrderMapper.selectCount(
                new QueryWrapper<VoucherOrder>().in("status", List.of(2, 3))));
        long usedOrders = safeCount(voucherOrderMapper.selectCount(
                new QueryWrapper<VoucherOrder>().eq("status", 3)));

        List<Map<String, Object>> funnel = new ArrayList<>(4);
        funnel.add(funnelStage("在架优惠券", activeVouchers));
        funnel.add(funnelStage("已创建订单", totalOrders));
        funnel.add(funnelStage("已支付订单", paidOrders));
        funnel.add(funnelStage("已核销订单", usedOrders));
        return funnel;
    }

    private Map<String, Object> funnelStage(String name, long value) {
        Map<String, Object> stage = new LinkedHashMap<>();
        stage.put("name", name);
        stage.put("value", value);
        return stage;
    }

    private Map<Long, Long> loadPayValues(List<VoucherOrder> orders) {
        Set<Long> voucherIds = orders.stream()
                .map(VoucherOrder::getVoucherId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (voucherIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return voucherMapper.selectByIds(voucherIds).stream()
                .collect(Collectors.toMap(
                        Voucher::getId,
                        v -> v.getPayValue() == null ? 0L : v.getPayValue(),
                        (a, b) -> a));
    }

    private int clampDays(int days) {
        if (days <= 0) {
            return 7;
        }
        return Math.min(90, days);
    }

    private long safeCount(Long value) {
        return value == null ? 0L : value;
    }

    private double roundYuan(long fen) {
        return Math.round(fen) / 100.0;
    }
}
