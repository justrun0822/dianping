package com.hmdp.controller.admin;

import com.hmdp.dto.Result;
import com.hmdp.security.RequireAdminPermission;
import com.hmdp.service.admin.AdminContentAndOrderService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/admin/order")
@RequireAdminPermission({"order", "dashboard"})
@RequiredArgsConstructor
public class AdminOrderController {

    private final AdminContentAndOrderService contentAndOrderService;

    @GetMapping("/page")
    public Result page(
            @RequestParam(value = "current", defaultValue = "1") @Min(1) Integer current,
            @RequestParam(value = "size", defaultValue = "10") @Min(1) @Max(100) Integer size,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "status", required = false) Integer status,
            @RequestParam(value = "type", required = false) Integer type,
            @RequestParam(value = "startDate", required = false) String startDate,
            @RequestParam(value = "endDate", required = false) String endDate) {
        return Result.ok(contentAndOrderService.pageOrders(
                current, size, keyword, status, type, startDate, endDate));
    }

    @GetMapping("/{id}")
    public Result detail(@PathVariable("id") @Positive Long id) {
        return Result.ok(contentAndOrderService.getOrder(id));
    }
}
