package com.hmdp.service.admin;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.hmdp.dto.UserDTO;
import com.hmdp.dto.admin.AdminSystemDTOs;
import com.hmdp.entity.AdminRole;
import com.hmdp.entity.AdminUser;
import com.hmdp.mapper.AdminRoleMapper;
import com.hmdp.mapper.AdminUserMapper;
import com.hmdp.utils.UserHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminSystemService {

    private static final String BUILTIN_ADMIN = "admin";
    private static final String SUPER_ADMIN_CODE = "SUPER_ADMIN";

    private final AdminUserMapper adminUserMapper;
    private final AdminRoleMapper adminRoleMapper;
    private final PasswordEncoder passwordEncoder;
    private final AdminAuthService adminAuthService;

    // -------------------- 管理员账号管理 --------------------

    public List<AdminSystemDTOs.AdminAccountView> listAdmins() {
        List<AdminUser> admins = adminUserMapper.selectList(
                new QueryWrapper<AdminUser>().orderByAsc("id"));
        Map<Long, AdminRole> roles = adminRoleMapper.selectList(null).stream()
                .collect(Collectors.toMap(AdminRole::getId, Function.identity()));
        return admins.stream().map(admin -> {
            AdminRole role = roles.get(admin.getRoleId());
            return new AdminSystemDTOs.AdminAccountView()
                    .setId(admin.getId())
                    .setUsername(admin.getUsername())
                    .setRealName(admin.getRealName())
                    .setAvatar(admin.getAvatar())
                    .setRoleId(admin.getRoleId())
                    .setRoleName(role != null ? role.getName() : "未分配")
                    .setPhone(admin.getPhone())
                    .setStatus(admin.getStatus() == null ? 1 : admin.getStatus())
                    .setCreateTime(admin.getCreateTime());
        }).collect(Collectors.toList());
    }

    @Transactional
    public Long saveAdmin(AdminSystemDTOs.AdminAccountSaveRequest request) {
        String username = request.getUsername().trim();
        AdminRole role = resolveRole(request.getRoleId(), request.getRoleName());
        int status = request.getStatus() == null ? 1 : request.getStatus();

        if (request.getId() == null) {
            if (StrUtil.isBlank(request.getPassword()) || request.getPassword().length() < 6) {
                throw new IllegalArgumentException("新增管理员必须设置至少 6 位初始密码");
            }
            Long duplicates = adminUserMapper.selectCount(
                    new QueryWrapper<AdminUser>().eq("username", username));
            if (duplicates != null && duplicates > 0L) {
                throw new IllegalArgumentException("登录账号已存在");
            }
            AdminUser admin = new AdminUser()
                    .setUsername(username)
                    .setPassword(passwordEncoder.encode(request.getPassword()))
                    .setRealName(request.getRealName().trim())
                    .setAvatar("/imgs/icons/default-icon.png")
                    .setPhone(request.getPhone() == null ? "" : request.getPhone().trim())
                    .setRoleId(role.getId())
                    .setStatus(status)
                    .setCreateTime(LocalDateTime.now())
                    .setUpdateTime(LocalDateTime.now());
            adminUserMapper.insert(admin);
            return admin.getId();
        }

        AdminUser existing = adminUserMapper.selectById(request.getId());
        if (existing == null) {
            throw new IllegalArgumentException("管理员账号不存在");
        }
        if (BUILTIN_ADMIN.equalsIgnoreCase(existing.getUsername())) {
            if (status == 0) {
                throw new IllegalArgumentException("不能禁用内置超级管理员账号");
            }
            if (!BUILTIN_ADMIN.equalsIgnoreCase(username)) {
                throw new IllegalArgumentException("不能修改内置超级管理员登录账号");
            }
            if (!SUPER_ADMIN_CODE.equalsIgnoreCase(role.getCode())) {
                throw new IllegalArgumentException("不能降级内置超级管理员角色");
            }
        }
        Long duplicateOther = adminUserMapper.selectCount(
                new QueryWrapper<AdminUser>().eq("username", username).ne("id", existing.getId()));
        if (duplicateOther != null && duplicateOther > 0L) {
            throw new IllegalArgumentException("登录账号已被其他管理员使用");
        }
        existing.setUsername(username)
                .setRealName(request.getRealName().trim())
                .setPhone(request.getPhone() == null ? "" : request.getPhone().trim())
                .setRoleId(role.getId())
                .setStatus(status)
                .setUpdateTime(LocalDateTime.now());
        boolean passwordChanged = false;
        if (StrUtil.isNotBlank(request.getPassword())) {
            if (request.getPassword().length() < 6) {
                throw new IllegalArgumentException("密码长度至少 6 位");
            }
            existing.setPassword(passwordEncoder.encode(request.getPassword()));
            passwordChanged = true;
        }
        adminUserMapper.updateById(existing);
        if (passwordChanged || status == 0) {
            adminAuthService.revokeAllSessions(existing.getId());
        }
        return existing.getId();
    }

    @Transactional
    public void resetPassword(Long id, String newPassword) {
        AdminUser existing = adminUserMapper.selectById(id);
        if (existing == null) {
            throw new IllegalArgumentException("管理员账号不存在");
        }
        existing.setPassword(passwordEncoder.encode(newPassword));
        existing.setUpdateTime(LocalDateTime.now());
        adminUserMapper.updateById(existing);
        adminAuthService.revokeAllSessions(id);
    }

    @Transactional
    public void deleteAdmin(Long id) {
        AdminUser existing = adminUserMapper.selectById(id);
        if (existing == null) {
            throw new IllegalArgumentException("管理员账号不存在");
        }
        if (BUILTIN_ADMIN.equalsIgnoreCase(existing.getUsername())) {
            throw new IllegalArgumentException("不能删除内置超级管理员账号");
        }
        UserDTO current = UserHolder.getUser();
        if (current != null && existing.getId().equals(current.getId())) {
            throw new IllegalArgumentException("不能删除当前登录账号");
        }
        adminUserMapper.deleteById(id);
        adminAuthService.revokeAllSessions(id);
    }

    // -------------------- 角色与权限管理 --------------------

    public List<AdminSystemDTOs.RoleView> listRoles() {
        return adminRoleMapper.selectList(new QueryWrapper<AdminRole>().orderByAsc("id"))
                .stream()
                .map(role -> new AdminSystemDTOs.RoleView()
                        .setId(role.getId())
                        .setName(role.getName())
                        .setCode(role.getCode())
                        .setDescription(role.getDescription())
                        .setPermissions(adminAuthService.parsePermissions(role.getPermissions()))
                        .setStatus(role.getStatus() == null ? 1 : role.getStatus())
                        .setCreateTime(role.getCreateTime()))
                .collect(Collectors.toList());
    }

    @Transactional
    public Long saveRole(AdminSystemDTOs.RoleSaveRequest request) {
        String code = request.getCode().trim().toUpperCase();
        List<String> perms = request.getPermissions() == null
                ? Collections.emptyList()
                : request.getPermissions();
        String permsJson = JSONUtil.toJsonStr(perms);

        if (request.getId() == null) {
            Long duplicates = adminRoleMapper.selectCount(
                    new QueryWrapper<AdminRole>().eq("code", code));
            if (duplicates != null && duplicates > 0L) {
                throw new IllegalArgumentException("角色编码已存在");
            }
            AdminRole role = new AdminRole()
                    .setName(request.getName().trim())
                    .setCode(code)
                    .setDescription(request.getDescription() == null ? "" : request.getDescription().trim())
                    .setPermissions(permsJson)
                    .setStatus(request.getStatus())
                    .setCreateTime(LocalDateTime.now())
                    .setUpdateTime(LocalDateTime.now());
            adminRoleMapper.insert(role);
            return role.getId();
        }

        AdminRole existing = adminRoleMapper.selectById(request.getId());
        if (existing == null) {
            throw new IllegalArgumentException("角色不存在");
        }
        if (SUPER_ADMIN_CODE.equalsIgnoreCase(existing.getCode()) && Integer.valueOf(0).equals(request.getStatus())) {
            throw new IllegalArgumentException("不能禁用超级管理员角色");
        }
        Long duplicateOther = adminRoleMapper.selectCount(
                new QueryWrapper<AdminRole>().eq("code", code).ne("id", existing.getId()));
        if (duplicateOther != null && duplicateOther > 0L) {
            throw new IllegalArgumentException("角色编码已被其他角色使用");
        }
        existing.setName(request.getName().trim())
                .setCode(SUPER_ADMIN_CODE.equalsIgnoreCase(existing.getCode()) ? SUPER_ADMIN_CODE : code)
                .setDescription(request.getDescription() == null ? "" : request.getDescription().trim())
                .setPermissions(SUPER_ADMIN_CODE.equalsIgnoreCase(existing.getCode()) ? "[\"*\"]" : permsJson)
                .setStatus(request.getStatus())
                .setUpdateTime(LocalDateTime.now());
        adminRoleMapper.updateById(existing);
        return existing.getId();
    }

    @Transactional
    public void deleteRole(Long id) {
        AdminRole existing = adminRoleMapper.selectById(id);
        if (existing == null) {
            throw new IllegalArgumentException("角色不存在");
        }
        if (SUPER_ADMIN_CODE.equalsIgnoreCase(existing.getCode())) {
            throw new IllegalArgumentException("不能删除超级管理员角色");
        }
        Long assignedAdmins = adminUserMapper.selectCount(
                new QueryWrapper<AdminUser>().eq("role_id", id));
        if (assignedAdmins != null && assignedAdmins > 0L) {
            throw new IllegalArgumentException("该角色仍被管理员账号使用，请先变更账号角色");
        }
        adminRoleMapper.deleteById(id);
    }

    private AdminRole resolveRole(Long roleId, String roleName) {
        AdminRole role = null;
        if (roleId != null) {
            role = adminRoleMapper.selectById(roleId);
        } else if (StrUtil.isNotBlank(roleName)) {
            role = adminRoleMapper.selectOne(
                    new QueryWrapper<AdminRole>().eq("name", roleName.trim()));
        }
        if (role == null) {
            throw new IllegalArgumentException("所选角色不存在");
        }
        return role;
    }
}
