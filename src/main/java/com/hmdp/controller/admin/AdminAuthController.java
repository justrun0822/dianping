package com.hmdp.controller.admin;

import com.hmdp.dto.Result;
import com.hmdp.dto.admin.AdminAuthDTOs;
import com.hmdp.service.RefreshTokenCookieService;
import com.hmdp.service.admin.AdminAuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminAuthController {

    private final AdminAuthService adminAuthService;
    private final RefreshTokenCookieService refreshTokenCookieService;

    @PostMapping("/login")
    public Result login(
            @Valid @RequestBody AdminAuthDTOs.LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        AdminAuthService.IssuedAdminSession session =
                adminAuthService.login(request, httpRequest.getRemoteAddr());
        refreshTokenCookieService.writeAdmin(
                httpResponse, session.refreshToken(), adminAuthService.refreshMaxAgeSeconds());
        return Result.ok(session.accessToken());
    }

    @PostMapping("/refresh")
    public Result refresh(
            @CookieValue(value = RefreshTokenCookieService.ADMIN_COOKIE_NAME, required = false)
            String refreshToken,
            HttpServletResponse httpResponse) {
        try {
            AdminAuthService.IssuedAdminSession session = adminAuthService.refresh(refreshToken);
            refreshTokenCookieService.writeAdmin(
                    httpResponse, session.refreshToken(), adminAuthService.refreshMaxAgeSeconds());
            return Result.ok(session.accessToken());
        } catch (RuntimeException e) {
            refreshTokenCookieService.clearAdmin(httpResponse);
            throw e;
        }
    }

    @GetMapping("/me")
    public Result me() {
        return Result.ok(adminAuthService.currentAdminInfo());
    }

    @PostMapping("/logout")
    public Result logout(
            HttpServletRequest request,
            HttpServletResponse response,
            @CookieValue(value = RefreshTokenCookieService.ADMIN_COOKIE_NAME, required = false)
            String refreshToken) {
        adminAuthService.logout(request.getHeader("Authorization"), refreshToken);
        refreshTokenCookieService.clearAdmin(response);
        return Result.ok();
    }
}
