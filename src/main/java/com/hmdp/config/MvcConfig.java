package com.hmdp.config;

import com.hmdp.interceptor.UvStatisticsInterceptor;
import com.hmdp.service.UvStatisticsService;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import lombok.RequiredArgsConstructor;

@Configuration
@RequiredArgsConstructor
public class MvcConfig implements WebMvcConfigurer {
    private final UvStatisticsService uvStatisticsService;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new UvStatisticsInterceptor(uvStatisticsService))
                .addPathPatterns("/**").order(1);
    }
}
