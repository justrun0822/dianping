package com.hmdp.controller.admin;

import com.hmdp.dto.Result;
import com.hmdp.dto.admin.AdminSystemDTOs;
import com.hmdp.security.RequireAdminPermission;
import com.hmdp.service.admin.AdminSystemService;
import jakarta.validation.Valid;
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
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/admin/system")
@RequireAdminPermission("system")
@RequiredArgsConstructor
public class AdminSystemController {

    private final AdminSystemService systemService;

    @GetMapping("/admins")
    public Result listAdmins() {
        return Result.ok(systemService.listAdmins());
    }

    @PostMapping("/admins")
    public Result createAdmin(@Valid @RequestBody AdminSystemDTOs.AdminAccountSaveRequest request) {
        request.setId(null);
        return Result.ok(systemService.saveAdmin(request));
    }

    @PutMapping("/admins")
    public Result updateAdmin(@Valid @RequestBody AdminSystemDTOs.AdminAccountSaveRequest request) {
        if (request.getId() == null) {
            throw new IllegalArgumentException("管理员 ID 不能为空");
        }
        systemService.saveAdmin(request);
        return Result.ok();
    }

    @PutMapping("/admins/{id}/reset-password")
    public Result resetPassword(
            @PathVariable("id") @Positive Long id,
            @Valid @RequestBody AdminSystemDTOs.ResetPasswordRequest request) {
        systemService.resetPassword(id, request.getNewPassword());
        return Result.ok();
    }

    @DeleteMapping("/admins/{id}")
    public Result deleteAdmin(@PathVariable("id") @Positive Long id) {
        systemService.deleteAdmin(id);
        return Result.ok();
    }

    @GetMapping("/roles")
    public Result listRoles() {
        return Result.ok(systemService.listRoles());
    }

    @PostMapping("/roles")
    public Result createRole(@Valid @RequestBody AdminSystemDTOs.RoleSaveRequest request) {
        request.setId(null);
        return Result.ok(systemService.saveRole(request));
    }

    @PutMapping("/roles")
    public Result updateRole(@Valid @RequestBody AdminSystemDTOs.RoleSaveRequest request) {
        if (request.getId() == null) {
            throw new IllegalArgumentException("角色 ID 不能为空");
        }
        systemService.saveRole(request);
        return Result.ok();
    }

    @DeleteMapping("/roles/{id}")
    public Result deleteRole(@PathVariable("id") @Positive Long id) {
        systemService.deleteRole(id);
        return Result.ok();
    }
}
