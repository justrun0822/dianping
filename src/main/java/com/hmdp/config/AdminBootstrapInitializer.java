package com.hmdp.config;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.hmdp.entity.AdminRole;
import com.hmdp.entity.AdminUser;
import com.hmdp.mapper.AdminRoleMapper;
import com.hmdp.mapper.AdminUserMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * Seeds a single initial administrator account when tb_admin_user is empty
 * and an explicit bootstrap password is configured.
 */
@Slf4j
@Component
@Order(5)
public class AdminBootstrapInitializer implements ApplicationRunner {

    private final AdminUserMapper adminUserMapper;
    private final AdminRoleMapper adminRoleMapper;
    private final PasswordEncoder passwordEncoder;
    private final String bootstrapUsername;
    private final String bootstrapPassword;

    public AdminBootstrapInitializer(
            AdminUserMapper adminUserMapper,
            AdminRoleMapper adminRoleMapper,
            PasswordEncoder passwordEncoder,
            @Value("${hmdp.admin.bootstrap-username:admin}") String bootstrapUsername,
            @Value("${hmdp.admin.bootstrap-password:}") String bootstrapPassword) {
        this.adminUserMapper = adminUserMapper;
        this.adminRoleMapper = adminRoleMapper;
        this.passwordEncoder = passwordEncoder;
        this.bootstrapUsername = bootstrapUsername;
        this.bootstrapPassword = bootstrapPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (bootstrapUsername == null || bootstrapUsername.isBlank()
                || bootstrapPassword == null || bootstrapPassword.isBlank()) {
            return;
        }
        try {
            Long existingCount = adminUserMapper.selectCount(null);
            if (existingCount != null && existingCount > 0L) {
                return;
            }
            AdminRole superRole = adminRoleMapper.selectOne(
                    new QueryWrapper<AdminRole>().eq("code", "SUPER_ADMIN"));
            if (superRole == null) {
                superRole = new AdminRole()
                        .setName("超级管理员")
                        .setCode("SUPER_ADMIN")
                        .setDescription("拥有系统全部管理权限")
                        .setPermissions("[\"*\"]")
                        .setStatus(1)
                        .setCreateTime(LocalDateTime.now())
                        .setUpdateTime(LocalDateTime.now());
                adminRoleMapper.insert(superRole);
            }
            AdminUser admin = new AdminUser()
                    .setUsername(bootstrapUsername.trim())
                    .setPassword(passwordEncoder.encode(bootstrapPassword))
                    .setRealName("系统管理员")
                    .setAvatar("/imgs/icons/default-icon.png")
                    .setPhone("13800138000")
                    .setRoleId(superRole.getId())
                    .setStatus(1)
                    .setCreateTime(LocalDateTime.now())
                    .setUpdateTime(LocalDateTime.now());
            adminUserMapper.insert(admin);
            log.warn("Initialized bootstrap admin user '{}'", admin.getUsername());
        } catch (RuntimeException e) {
            log.warn("Bootstrap admin initialization skipped", e);
        }
    }
}
