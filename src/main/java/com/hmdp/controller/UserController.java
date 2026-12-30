package com.hmdp.controller;

import cn.hutool.core.bean.BeanUtil;
import com.hmdp.dto.LoginFormDTO;
import com.hmdp.dto.Result;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.User;
import com.hmdp.entity.UserInfo;
import com.hmdp.security.RequireAdminPermission;
import com.hmdp.service.IUserInfoService;
import com.hmdp.service.IUserService;
import com.hmdp.service.JwtBlacklistService;
import com.hmdp.service.RefreshTokenCookieService;
import com.hmdp.service.RefreshTokenService;
import com.hmdp.service.UserStatsService;
import com.hmdp.service.UvStatisticsService;
import com.hmdp.utils.JwtService;
import com.hmdp.utils.UserHolder;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/user")
@Validated
@RequiredArgsConstructor
public class UserController {
    private final IUserService userService;
    private final IUserInfoService userInfoService;
    private final JwtService jwtService;
    private final JwtBlacklistService jwtBlacklistService;
    private final RefreshTokenService refreshTokenService;
    private final RefreshTokenCookieService refreshTokenCookieService;
    private final UvStatisticsService uvStatisticsService;
    private final UserStatsService userStatsService;

    @PostMapping("code")
    public Result sendCode(
            @RequestParam("phone")
            @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式错误") String phone,
            HttpServletRequest request) {
        return userService.sendCode(phone, request.getRemoteAddr());
    }

    @PostMapping("/login")
    public Result login(
            @Valid @RequestBody LoginFormDTO loginForm,
            HttpServletRequest request,
            HttpServletResponse response) {
        Result result = userService.login(loginForm, request.getRemoteAddr());
        if (!Boolean.TRUE.equals(result.getSuccess())) {
            return result;
        }
        String accessToken = String.valueOf(result.getData());
        Claims accessClaims = jwtService.parseToken(accessToken);
        RefreshTokenService.IssuedRefreshToken refreshToken =
                refreshTokenService.issue(
                        Long.valueOf(accessClaims.getSubject()), RefreshTokenService.SCOPE_USER);
        refreshTokenCookieService.write(
                response, refreshToken.token(), refreshTokenService.maxAgeSeconds());
        return result;
    }

    @PostMapping("/refresh")
    public Result refresh(
            @CookieValue(value = RefreshTokenCookieService.COOKIE_NAME, required = false)
            String refreshToken,
            HttpServletResponse response) {
        RefreshTokenService.IssuedRefreshToken rotated =
                refreshTokenService.rotate(refreshToken, RefreshTokenService.SCOPE_USER);
        User user = userService.getById(rotated.userId());
        if (user == null || Integer.valueOf(0).equals(user.getStatus())) {
            refreshTokenService.revoke(rotated.token(), RefreshTokenService.SCOPE_USER);
            refreshTokenCookieService.clear(response);
            throw new com.hmdp.exception.RefreshTokenException(
                    "REFRESH_TOKEN_USER_MISSING", "登录用户不存在或已禁用");
        }
        UserDTO userDTO = BeanUtil.copyProperties(user, UserDTO.class);
        userDTO.setPrincipalType(JwtService.PRINCIPAL_USER);
        String accessToken = jwtService.createToken(userDTO);
        refreshTokenCookieService.write(
                response, rotated.token(), refreshTokenService.maxAgeSeconds());
        return Result.ok(accessToken);
    }

    @PostMapping("/logout")
    public Result logout(
            HttpServletRequest request,
            HttpServletResponse response,
            @CookieValue(value = RefreshTokenCookieService.COOKIE_NAME, required = false)
            String refreshToken) {
        String token = jwtService.resolveToken(request.getHeader("Authorization"));
        if (token != null) {
            try {
                Claims claims = jwtService.parseToken(token);
                if (JwtService.PRINCIPAL_USER.equals(jwtService.toUserDTO(claims).getPrincipalType())) {
                    jwtBlacklistService.revoke(claims);
                }
            } catch (JwtException | IllegalArgumentException ignored) {
                // 无效 token 没有可撤销的服务端状态。
            }
        }
        refreshTokenService.revoke(refreshToken, RefreshTokenService.SCOPE_USER);
        refreshTokenCookieService.clear(response);
        UserHolder.removeUser();
        return Result.ok();
    }

    @GetMapping("/me")
    public Result me() {
        return Result.ok(UserHolder.getUser());
    }

    @GetMapping("/stats")
    public Result stats() {
        return Result.ok(userStatsService.currentUserStats());
    }

    @GetMapping("/info/{id}")
    public Result info(@PathVariable("id") Long userId) {
        UserInfo info = userInfoService.getById(userId);
        if (info == null) {
            return Result.ok();
        }
        info.setCreateTime(null);
        info.setUpdateTime(null);
        return Result.ok(info);
    }

    @GetMapping("/{id}")
    public Result queryUserById(@PathVariable("id") Long userId) {
        User user = userService.getById(userId);
        if (user == null) {
            return Result.ok();
        }
        return Result.ok(BeanUtil.copyProperties(user, UserDTO.class));
    }

    @PostMapping("/sign")
    public Result sign() {
        return userService.sign();
    }

    @GetMapping("/sign/count")
    public Result signCount() {
        return userService.signCount();
    }

    @GetMapping("/sign/month")
    public Result signMonthDays() {
        return userService.signMonthDays();
    }

    @RequireAdminPermission({"statistics", "dashboard"})
    @GetMapping("/uv/count")
    public Result uvCount(
            @RequestParam(value = "date", required = false) String date) {
        LocalDate targetDate = date == null || date.trim().isEmpty()
                ? LocalDate.now()
                : LocalDate.parse(date);
        return Result.ok(uvStatisticsService.count(targetDate));
    }
}
