package com.hmdp.interceptor;

import com.hmdp.dto.UserDTO;
import com.hmdp.service.UvStatisticsService;
import com.hmdp.utils.UserHolder;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

public class UvStatisticsInterceptor implements HandlerInterceptor {

    private final UvStatisticsService uvStatisticsService;

    public UvStatisticsInterceptor(UvStatisticsService uvStatisticsService) {
        this.uvStatisticsService = uvStatisticsService;
    }

    @Override
    public boolean preHandle(
            HttpServletRequest request,
            HttpServletResponse response,
            Object handler) {
        UserDTO user = UserHolder.getUser();
        String visitorId = user == null
                ? "ip:" + request.getRemoteAddr()
                : "user:" + user.getId();
        uvStatisticsService.record(visitorId);
        return true;
    }
}
