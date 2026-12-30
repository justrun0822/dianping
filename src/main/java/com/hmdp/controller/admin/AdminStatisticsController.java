package com.hmdp.controller.admin;

import com.hmdp.dto.Result;
import com.hmdp.security.RequireAdminPermission;
import com.hmdp.service.admin.AdminStatisticsService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/admin/statistics")
@RequireAdminPermission({"statistics", "dashboard"})
@RequiredArgsConstructor
public class AdminStatisticsController {

    private final AdminStatisticsService statisticsService;

    @GetMapping("/overview")
    public Result overview() {
        return Result.ok(statisticsService.overview());
    }

    @GetMapping("/user-trend")
    public Result userTrend(
            @RequestParam(value = "days", defaultValue = "7") @Min(1) @Max(90) Integer days) {
        return Result.ok(statisticsService.userTrend(days));
    }

    @GetMapping("/order-trend")
    public Result orderTrend(
            @RequestParam(value = "days", defaultValue = "7") @Min(1) @Max(90) Integer days) {
        return Result.ok(statisticsService.orderTrend(days));
    }

    @GetMapping("/shop-type")
    public Result shopTypeStats() {
        return Result.ok(statisticsService.shopTypeStats());
    }

    @GetMapping("/voucher-funnel")
    public Result voucherFunnel() {
        return Result.ok(statisticsService.voucherFunnel());
    }
}
