package com.hmdp.service.admin;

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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminAuthServiceTest {

    private static final String SECRET =
            "YWRtaW4tYXV0aC10ZXN0LXNlY3JldC1tdXN0LWJlLWxvbmdlci10aGFuLTMyLWJ5dGVz";

    private AdminUserMapper adminUserMapper;
    private AdminRoleMapper adminRoleMapper;
    private PasswordEncoder passwordEncoder;
    private JwtService jwtService;
    private JwtBlacklistService blacklistService;
    private RefreshTokenService refreshTokenService;
    private AdminLoginRateLimiter rateLimiter;
    private AdminAuthService service;

    @BeforeEach
    void setUp() {
        adminUserMapper = mock(AdminUserMapper.class);
        adminRoleMapper = mock(AdminRoleMapper.class);
        passwordEncoder = new BCryptPasswordEncoder();
        jwtService = new JwtService(SECRET, "hmdp-test", 15);
        blacklistService = mock(JwtBlacklistService.class);
        refreshTokenService = mock(RefreshTokenService.class);
        rateLimiter = mock(AdminLoginRateLimiter.class);
        service = new AdminAuthService(
                adminUserMapper, adminRoleMapper, passwordEncoder,
                jwtService, blacklistService, refreshTokenService, rateLimiter);
    }

    @AfterEach
    void clearHolder() {
        UserHolder.removeUser();
    }

    @Test
    void loginIssuesAdminScopedSessionChecksRateLimitAndRejectsInvalidCredentials() {
        AdminRole role = new AdminRole()
                .setId(1L)
                .setName("超级管理员")
                .setCode("SUPER_ADMIN")
                .setPermissions("[\"*\"]")
                .setStatus(1);
        AdminUser admin = new AdminUser()
                .setId(10L)
                .setUsername("admin")
                .setPassword(passwordEncoder.encode("secret123"))
                .setRealName("系统管理员")
                .setAvatar("/imgs/icons/default-icon.png")
                .setRoleId(1L)
                .setStatus(1);

        when(adminUserMapper.selectOne(any())).thenReturn(admin);
        when(adminRoleMapper.selectById(1L)).thenReturn(role);
        when(refreshTokenService.issue(10L, RefreshTokenService.SCOPE_ADMIN)).thenReturn(
                new RefreshTokenService.IssuedRefreshToken(10L, "s1", "j1", "refresh.jwt"));

        AdminAuthDTOs.LoginRequest okReq = new AdminAuthDTOs.LoginRequest();
        okReq.setUsername("admin");
        okReq.setPassword("secret123");
        AdminAuthService.IssuedAdminSession session = service.login(okReq, "127.0.0.1");

        Claims claims = jwtService.parseToken(session.accessToken());
        UserDTO parsed = jwtService.toUserDTO(claims);
        assertEquals(10L, parsed.getId());
        assertEquals("ADMIN", parsed.getRole());
        assertEquals(JwtService.PRINCIPAL_ADMIN, parsed.getPrincipalType());
        assertEquals("refresh.jwt", session.refreshToken());
        verify(rateLimiter).checkAllowed("admin", "127.0.0.1");
        verify(rateLimiter).clearAccountFailures("admin");

        AdminAuthDTOs.LoginRequest badReq = new AdminAuthDTOs.LoginRequest();
        badReq.setUsername("admin");
        badReq.setPassword("wrong-pass");
        assertThrows(IllegalArgumentException.class, () -> service.login(badReq, "127.0.0.1"));
        verify(rateLimiter).recordFailure("admin", "127.0.0.1");

        admin.setStatus(0);
        assertThrows(IllegalArgumentException.class, () -> service.login(okReq, "127.0.0.1"));
    }

    @Test
    void refreshRotatesAdminScopedSessionAndRejectsDisabledAdmin() {
        AdminRole role = new AdminRole().setId(1L).setStatus(1);
        AdminUser admin = new AdminUser()
                .setId(10L)
                .setUsername("admin")
                .setRoleId(1L)
                .setStatus(1);
        when(refreshTokenService.rotate("old.refresh", RefreshTokenService.SCOPE_ADMIN)).thenReturn(
                new RefreshTokenService.IssuedRefreshToken(10L, "s1", "j2", "new.refresh"));
        when(adminUserMapper.selectById(10L)).thenReturn(admin);
        when(adminRoleMapper.selectById(1L)).thenReturn(role);

        AdminAuthService.IssuedAdminSession rotated = service.refresh("old.refresh");
        assertEquals("new.refresh", rotated.refreshToken());
        assertEquals(10L, jwtService.toUserDTO(jwtService.parseToken(rotated.accessToken())).getId());

        admin.setStatus(0);
        assertThrows(RefreshTokenException.class, () -> service.refresh("old.refresh"));
        verify(refreshTokenService).revoke("new.refresh", RefreshTokenService.SCOPE_ADMIN);
    }

    @Test
    void currentAdminInfoFailsClosedOnMissingDisabledOrWrongPrincipalType() {
        AdminRole role = new AdminRole()
                .setId(2L)
                .setName("运营管理员")
                .setPermissions("[\"dashboard\",\"shop\"]")
                .setStatus(1);
        AdminUser admin = new AdminUser()
                .setId(20L)
                .setUsername("ops")
                .setRealName("运营小明")
                .setRoleId(2L)
                .setStatus(1);
        when(adminUserMapper.selectById(20L)).thenReturn(admin);
        when(adminRoleMapper.selectById(2L)).thenReturn(role);

        UserDTO principal = new UserDTO();
        principal.setId(20L);
        principal.setNickName("ops");
        principal.setRole("ADMIN");
        principal.setPrincipalType(JwtService.PRINCIPAL_ADMIN);
        UserHolder.saveUser(principal);

        AdminAuthDTOs.AdminInfo info = service.currentAdminInfo();
        assertEquals("运营小明", info.getName());
        assertEquals(List.of("运营管理员"), info.getRoles());
        assertEquals(List.of("dashboard", "shop"), info.getPermissions());

        // Deleted admin must fail closed (never fall back to wildcard "*").
        when(adminUserMapper.selectById(20L)).thenReturn(null);
        assertThrows(SecurityException.class, () -> service.currentAdminInfo());

        // Disabled admin or disabled role must fail closed.
        admin.setStatus(0);
        when(adminUserMapper.selectById(20L)).thenReturn(admin);
        assertThrows(SecurityException.class, () -> service.currentAdminInfo());
        admin.setStatus(1);
        role.setStatus(0);
        assertThrows(SecurityException.class, () -> service.currentAdminInfo());

        // C-end USER principal type must fail closed even with role=ADMIN.
        role.setStatus(1);
        principal.setPrincipalType(JwtService.PRINCIPAL_USER);
        assertThrows(SecurityException.class, () -> service.currentAdminInfo());

        principal.setPrincipalType(JwtService.PRINCIPAL_ADMIN);
        String jwt = jwtService.createToken(principal);
        service.logout("Bearer " + jwt, "refresh.jwt");
        verify(blacklistService).revoke(any(Claims.class));
        verify(refreshTokenService).revoke("refresh.jwt", RefreshTokenService.SCOPE_ADMIN);
    }
}
