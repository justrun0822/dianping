package com.hmdp.controller.admin;

import com.hmdp.dto.Result;
import com.hmdp.dto.admin.AdminAuthDTOs;
import com.hmdp.security.RequireAdminPermission;
import com.hmdp.service.admin.AdminContentAndOrderService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/admin/blog")
@RequireAdminPermission("blog")
@RequiredArgsConstructor
public class AdminBlogController {

    private final AdminContentAndOrderService contentAndOrderService;

    @GetMapping("/page")
    public Result page(
            @RequestParam(value = "current", defaultValue = "1") @Min(1) Integer current,
            @RequestParam(value = "size", defaultValue = "10") @Min(1) @Max(100) Integer size,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "status", required = false) Integer status) {
        return Result.ok(contentAndOrderService.pageBlogs(current, size, keyword, status));
    }

    @PutMapping("/{id}/status")
    public Result updateStatus(
            @PathVariable("id") @Positive Long id,
            @Valid @RequestBody AdminAuthDTOs.StatusUpdateRequest request) {
        contentAndOrderService.updateBlogStatus(id, request.getStatus());
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    public Result delete(@PathVariable("id") @Positive Long id) {
        contentAndOrderService.deleteBlog(id);
        return Result.ok();
    }
}
