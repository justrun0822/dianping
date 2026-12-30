package com.hmdp.controller.admin;

import com.hmdp.dto.Result;
import com.hmdp.dto.admin.AdminAuthDTOs;
import com.hmdp.dto.admin.AdminVoucherDTOs;
import com.hmdp.security.RequireAdminPermission;
import com.hmdp.service.admin.AdminShopAndVoucherService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/admin")
@RequireAdminPermission("voucher")
@RequiredArgsConstructor
public class AdminVoucherController {

    private final AdminShopAndVoucherService shopAndVoucherService;

    @GetMapping("/voucher/page")
    public Result pageVouchers(
            @RequestParam(value = "current", defaultValue = "1") @Min(1) Integer current,
            @RequestParam(value = "size", defaultValue = "10") @Min(1) @Max(100) Integer size,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "shopId", required = false) Long shopId,
            @RequestParam(value = "status", required = false) Integer status,
            @RequestParam(value = "type", required = false) Integer type) {
        return Result.ok(shopAndVoucherService.pageVouchers(current, size, keyword, shopId, status, type));
    }

    @PostMapping("/voucher")
    public Result createVoucher(@Valid @RequestBody AdminVoucherDTOs.VoucherSaveRequest request) {
        request.setId(null);
        return Result.ok(shopAndVoucherService.saveVoucher(request));
    }

    @PutMapping("/voucher")
    public Result updateVoucher(@Valid @RequestBody AdminVoucherDTOs.VoucherSaveRequest request) {
        if (request.getId() == null) {
            throw new IllegalArgumentException("优惠券 ID 不能为空");
        }
        shopAndVoucherService.saveVoucher(request);
        return Result.ok();
    }

    @PutMapping("/voucher/{id}/status")
    public Result updateVoucherStatus(
            @PathVariable("id") @Positive Long id,
            @Valid @RequestBody AdminAuthDTOs.StatusUpdateRequest request) {
        shopAndVoucherService.updateVoucherStatus(id, request.getStatus());
        return Result.ok();
    }

    @DeleteMapping("/voucher/{id}")
    public Result deleteVoucher(@PathVariable("id") @Positive Long id) {
        shopAndVoucherService.deleteVoucher(id);
        return Result.ok();
    }

    @GetMapping("/seckill/page")
    public Result pageSeckill(
            @RequestParam(value = "current", defaultValue = "1") @Min(1) Integer current,
            @RequestParam(value = "size", defaultValue = "10") @Min(1) @Max(100) Integer size,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "status", required = false) Integer status) {
        return Result.ok(shopAndVoucherService.pageSeckill(current, size, keyword, status));
    }

    @PostMapping("/seckill")
    public Result createSeckill(@Valid @RequestBody AdminVoucherDTOs.SeckillSaveRequest request) {
        request.setVoucherId(null);
        return Result.ok(shopAndVoucherService.saveSeckill(request));
    }

    @PutMapping("/seckill")
    public Result updateSeckill(@Valid @RequestBody AdminVoucherDTOs.SeckillSaveRequest request) {
        if (request.getVoucherId() == null) {
            throw new IllegalArgumentException("秒杀券 ID 不能为空");
        }
        shopAndVoucherService.saveSeckill(request);
        return Result.ok();
    }

    @PutMapping("/seckill/{voucherId}/close")
    public Result closeSeckill(@PathVariable("voucherId") @Positive Long voucherId) {
        shopAndVoucherService.closeSeckill(voucherId);
        return Result.ok();
    }
}
