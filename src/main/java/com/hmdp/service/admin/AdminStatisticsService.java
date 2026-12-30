package com.hmdp.service.admin;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.hmdp.entity.Shop;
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
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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

        Map<String, Object> orderSummary = voucherOrderMapper.selectOrderSalesOverview(startOfToday);
        long totalOrders = extractLong(orderSummary, "totalOrders");
        long todayOrders = extractLong(orderSummary, "todayOrders");
        long totalSalesFen = extractLong(orderSummary, "totalSalesFen");
        long todaySalesFen = extractLong(orderSummary, "todaySalesFen");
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

        List<Map<String, Object>> rows = userMapper.selectDailyUserTrend(start.atStartOfDay());
        Map<String, Long> counts = new HashMap<>();
        if (rows != null) {
            for (Map<String, Object> row : rows) {
                Object day = row.get("day");
                if (day != null) {
                    counts.put(String.valueOf(day), extractLong(row, "cnt"));
                }
            }
        }

        List<Map<String, Object>> trend = new ArrayList<>(safeDays);
        for (int i = 0; i < safeDays; i++) {
            LocalDate date = start.plusDays(i);
            Map<String, Object> point = new LinkedHashMap<>();
            point.put("date", date.format(LABEL_FORMATTER));
            point.put("fullDate", date.toString());
            point.put("count", counts.getOrDefault(date.toString(), 0L));
            trend.add(point);
        }
        return trend;
    }

    public List<Map<String, Object>> orderTrend(int days) {
        int safeDays = clampDays(days);
        LocalDate end = LocalDate.now();
        LocalDate start = end.minusDays(safeDays - 1L);

        List<Map<String, Object>> rows = voucherOrderMapper.selectDailyOrderTrend(start.atStartOfDay());
        Map<String, Long> orderCounts = new HashMap<>();
        Map<String, Long> salesFenByDate = new HashMap<>();
        if (rows != null) {
            for (Map<String, Object> row : rows) {
                Object day = row.get("day");
                if (day != null) {
                    String key = String.valueOf(day);
                    orderCounts.put(key, extractLong(row, "orders"));
                    salesFenByDate.put(key, extractLong(row, "salesFen"));
                }
            }
        }

        List<Map<String, Object>> trend = new ArrayList<>(safeDays);
        for (int i = 0; i < safeDays; i++) {
            LocalDate date = start.plusDays(i);
            String key = date.toString();
            Map<String, Object> point = new LinkedHashMap<>();
            point.put("date", date.format(LABEL_FORMATTER));
            point.put("fullDate", key);
            point.put("orders", orderCounts.getOrDefault(key, 0L));
            point.put("sales", roundYuan(salesFenByDate.getOrDefault(key, 0L)));
            trend.add(point);
        }
        return trend;
    }

    public List<Map<String, Object>> shopTypeStats() {
        List<Map<String, Object>> rows = shopMapper.selectShopTypeDistribution();
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        List<Map<String, Object>> items = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("typeId", extractLong(row, "typeId"));
            item.put("name", row.get("name") == null ? "其他" : String.valueOf(row.get("name")));
            item.put("value", extractLong(row, "value"));
            items.add(item);
        }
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

    private int clampDays(int days) {
        if (days <= 0) {
            return 7;
        }
        return Math.min(90, days);
    }

    private long safeCount(Long value) {
        return value == null ? 0L : value;
    }

    private long extractLong(Map<String, Object> map, String key) {
        if (map == null || map.isEmpty()) {
            return 0L;
        }
        Object raw = map.get(key);
        if (raw == null) {
            for (Map.Entry<String, Object> entry : map.entrySet()) {
                if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(key)) {
                    raw = entry.getValue();
                    break;
                }
            }
        }
        if (raw instanceof Number number) {
            return number.longValue();
        }
        if (raw == null) {
            return 0L;
        }
        try {
            return Long.parseLong(String.valueOf(raw));
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    private double roundYuan(long fen) {
        return Math.round(fen) / 100.0;
    }
}
