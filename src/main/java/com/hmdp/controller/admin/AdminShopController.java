package com.hmdp.controller.admin;

import com.hmdp.dto.Result;
import com.hmdp.dto.admin.AdminAuthDTOs;
import com.hmdp.dto.admin.AdminShopDTOs;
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
@RequiredArgsConstructor
public class AdminShopController {

    private final AdminShopAndVoucherService shopAndVoucherService;

    @GetMapping("/shop/page")
    @RequireAdminPermission({"shop:list", "dashboard", "voucher"})
    public Result pageShops(
            @RequestParam(value = "current", defaultValue = "1") @Min(1) Integer current,
            @RequestParam(value = "size", defaultValue = "10") @Min(1) @Max(100) Integer size,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "typeId", required = false) Long typeId,
            @RequestParam(value = "status", required = false) Integer status) {
        return Result.ok(shopAndVoucherService.pageShops(current, size, keyword, typeId, status));
    }

    @GetMapping("/shop/{id}")
    @RequireAdminPermission("shop:list")
    public Result getShop(@PathVariable("id") @Positive Long id) {
        return Result.ok(shopAndVoucherService.getShop(id));
    }

    @PostMapping("/shop")
    @RequireAdminPermission("shop:list")
    public Result createShop(@Valid @RequestBody AdminShopDTOs.ShopSaveRequest request) {
        return Result.ok(shopAndVoucherService.createShop(request));
    }

    @PutMapping("/shop")
    @RequireAdminPermission("shop:list")
    public Result updateShop(@Valid @RequestBody AdminShopDTOs.ShopSaveRequest request) {
        shopAndVoucherService.updateShop(request);
        return Result.ok();
    }

    @PutMapping("/shop/{id}/status")
    @RequireAdminPermission("shop:list")
    public Result updateShopStatus(
            @PathVariable("id") @Positive Long id,
            @Valid @RequestBody AdminAuthDTOs.StatusUpdateRequest request) {
        shopAndVoucherService.updateShopStatus(id, request.getStatus());
        return Result.ok();
    }

    @DeleteMapping("/shop/{id}")
    @RequireAdminPermission("shop:list")
    public Result deleteShop(@PathVariable("id") @Positive Long id) {
        shopAndVoucherService.deleteShop(id);
        return Result.ok();
    }

    @GetMapping("/shop-type/list")
    @RequireAdminPermission({"shop:type", "shop:list"})
    public Result listShopTypes() {
        return Result.ok(shopAndVoucherService.listShopTypes());
    }

    @PostMapping("/shop-type")
    @RequireAdminPermission("shop:type")
    public Result createShopType(@Valid @RequestBody AdminShopDTOs.ShopTypeSaveRequest request) {
        request.setId(null);
        return Result.ok(shopAndVoucherService.saveShopType(request));
    }

    @PutMapping("/shop-type")
    @RequireAdminPermission("shop:type")
    public Result updateShopType(@Valid @RequestBody AdminShopDTOs.ShopTypeSaveRequest request) {
        if (request.getId() == null) {
            throw new IllegalArgumentException("分类 ID 不能为空");
        }
        shopAndVoucherService.saveShopType(request);
        return Result.ok();
    }

    @DeleteMapping("/shop-type/{id}")
    @RequireAdminPermission("shop:type")
    public Result deleteShopType(@PathVariable("id") @Positive Long id) {
        shopAndVoucherService.deleteShopType(id);
        return Result.ok();
    }
}
