package com.hmdp.controller;

import cn.hutool.core.bean.BeanUtil;
import com.hmdp.dto.LoginFormDTO;
import com.hmdp.dto.Result;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.User;
import com.hmdp.entity.UserInfo;
import com.hmdp.service.IUserInfoService;
import com.hmdp.service.IUserService;
import com.hmdp.service.JwtBlacklistService;
import com.hmdp.service.UvStatisticsService;
import com.hmdp.utils.JwtService;
import com.hmdp.utils.UserHolder;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.validation.annotation.Validated;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;

import lombok.RequiredArgsConstructor;
import jakarta.servlet.http.HttpServletRequest;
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
    private final UvStatisticsService uvStatisticsService;

    /**
     * 生成验证码
     *
     * @param phone
     * @return
     */
    @PostMapping("code")
    public Result sendCode(
            @RequestParam("phone")
            @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式错误") String phone,
            HttpServletRequest request) {
        return userService.sendCode(phone, request.getRemoteAddr());
    }

    /**
     * 登录
     *
     * @param loginForm
     * @return
     */
    @PostMapping("/login")
    public Result login(@Valid @RequestBody LoginFormDTO loginForm) {
        return userService.login(loginForm);
    }

    /**
     * 退出登录
     *
     * @param request
     * @return
     */
    @PostMapping("/logout")
    public Result logout(HttpServletRequest request) {
        String token = jwtService.resolveToken(request.getHeader("Authorization"));
        if (token != null) {
            try {
                Claims claims = jwtService.parseToken(token);
                jwtBlacklistService.revoke(claims);
            } catch (JwtException | IllegalArgumentException ignored) {
                // 无效 token 没有可撤销的服务端状态。
            }
        }
        UserHolder.removeUser();
        return Result.ok();
    }

    @GetMapping("/me")
    public Result me() {
        return Result.ok(UserHolder.getUser());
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

    @GetMapping("/uv/count")
    public Result uvCount(
            @RequestParam(value = "date", required = false) String date) {
        LocalDate targetDate = date == null || date.trim().isEmpty()
                ? LocalDate.now()
                : LocalDate.parse(date);
        return Result.ok(uvStatisticsService.count(targetDate));
    }
}
