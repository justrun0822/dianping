package com.hmdp.service.admin;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.hmdp.dto.UserDTO;
import com.hmdp.dto.admin.AdminAuthDTOs;
import com.hmdp.entity.AdminRole;
import com.hmdp.entity.AdminUser;
import com.hmdp.exception.RefreshTokenException;
import com.hmdp.mapper.AdminRoleMapper;
import com.hmdp.mapper.AdminUserMapper;
import com.hmdp.service.JwtBlacklistService;
import com.hmdp.service.RefreshTokenService;
import com.hmdp.utils.JwtService;
import com.hmdp.utils.UserHolder;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AdminAuthService {

    private final AdminUserMapper adminUserMapper;
    private final AdminRoleMapper adminRoleMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final JwtBlacklistService jwtBlacklistService;
    private final RefreshTokenService refreshTokenService;
    private final AdminLoginRateLimiter loginRateLimiter;

    public IssuedAdminSession login(AdminAuthDTOs.LoginRequest request, String clientIp) {
        String username = request.getUsername().trim();
        loginRateLimiter.checkAllowed(username, clientIp);

        AdminUser admin = adminUserMapper.selectOne(
                new QueryWrapper<AdminUser>().eq("username", username));
        if (admin == null || !passwordEncoder.matches(request.getPassword(), admin.getPassword())) {
            loginRateLimiter.recordFailure(username, clientIp);
            throw new IllegalArgumentException("账号或密码错误");
        }
        assertActiveAdmin(admin);
        loginRateLimiter.clearAccountFailures(username);

        String accessToken = createAccessToken(admin);
        RefreshTokenService.IssuedRefreshToken refresh = refreshTokenService.issue(admin.getId());
        return new IssuedAdminSession(accessToken, refresh.token());
    }

    public IssuedAdminSession refresh(String refreshToken) {
        RefreshTokenService.IssuedRefreshToken rotated = refreshTokenService.rotate(refreshToken);
        AdminUser admin = adminUserMapper.selectById(rotated.userId());
        if (admin == null || Integer.valueOf(0).equals(admin.getStatus())) {
            refreshTokenService.revoke(rotated.token());
            throw new RefreshTokenException("ADMIN_SESSION_INVALID", "管理员账号不存在或已禁用");
        }
        if (admin.getRoleId() != null) {
            AdminRole role = adminRoleMapper.selectById(admin.getRoleId());
            if (role != null && Integer.valueOf(0).equals(role.getStatus())) {
                refreshTokenService.revoke(rotated.token());
                throw new RefreshTokenException("ADMIN_ROLE_DISABLED", "管理员所属角色已禁用");
            }
        }
        return new IssuedAdminSession(createAccessToken(admin), rotated.token());
    }

    public AdminAuthDTOs.AdminInfo currentAdminInfo() {
        UserDTO principal = UserHolder.getUser();
        if (principal == null) {
            throw new SecurityException("未登录");
        }
        AdminUser admin = adminUserMapper.selectOne(
                new QueryWrapper<AdminUser>().eq("username", principal.getNickName()));
        if (admin == null) {
            admin = adminUserMapper.selectById(principal.getId());
        }
        AdminAuthDTOs.AdminInfo info = new AdminAuthDTOs.AdminInfo();
        if (admin != null) {
            AdminRole role = admin.getRoleId() == null ? null : adminRoleMapper.selectById(admin.getRoleId());
            info.setId(admin.getId());
            info.setUsername(admin.getUsername());
            info.setName(admin.getRealName());
            info.setAvatar(admin.getAvatar() == null ? "" : admin.getAvatar());
            info.setRoles(role != null ? List.of(role.getName()) : List.of("管理员"));
            info.setPermissions(parsePermissions(role == null ? null : role.getPermissions()));
            return info;
        }
        info.setId(principal.getId());
        info.setUsername(principal.getNickName() != null ? principal.getNickName() : "admin");
        info.setName(principal.getNickName() != null ? principal.getNickName() : "系统管理员");
        info.setAvatar(principal.getIcon() == null ? "" : principal.getIcon());
        info.setRoles(List.of("超级管理员"));
        info.setPermissions(List.of("*"));
        return info;
    }

    public void logout(String authorizationHeader, String refreshToken) {
        String token = jwtService.resolveToken(authorizationHeader);
        if (token != null) {
            try {
                Claims claims = jwtService.parseToken(token);
                jwtBlacklistService.revoke(claims);
            } catch (JwtException | IllegalArgumentException ignored) {
                // Invalid or expired tokens do not need blacklisting.
            }
        }
        refreshTokenService.revoke(refreshToken);
        UserHolder.removeUser();
    }

    public long refreshMaxAgeSeconds() {
        return refreshTokenService.maxAgeSeconds();
    }

    public List<String> parsePermissions(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            return Collections.emptyList();
        }
        try {
            return JSONUtil.toList(rawJson, String.class);
        } catch (RuntimeException e) {
            return Collections.emptyList();
        }
    }

    private void assertActiveAdmin(AdminUser admin) {
        if (Integer.valueOf(0).equals(admin.getStatus())) {
            throw new IllegalArgumentException("该管理员账号已被禁用");
        }
        if (admin.getRoleId() != null) {
            AdminRole role = adminRoleMapper.selectById(admin.getRoleId());
            if (role != null && Integer.valueOf(0).equals(role.getStatus())) {
                throw new IllegalArgumentException("该管理员所属角色已被禁用");
            }
        }
    }

    private String createAccessToken(AdminUser admin) {
        UserDTO principal = new UserDTO();
        principal.setId(admin.getId());
        principal.setNickName(admin.getUsername());
        principal.setIcon(admin.getAvatar());
        principal.setRole("ADMIN");
        return jwtService.createToken(principal);
    }

    public record IssuedAdminSession(String accessToken, String refreshToken) {
    }
}
