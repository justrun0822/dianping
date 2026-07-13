package com.hmdp.service;

import com.hmdp.exception.RateLimitException;
import com.hmdp.config.BusinessMetrics;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.Arrays;

@Service
public class VerificationCodeRateLimiter {

    private static final DefaultRedisScript<Long> RATE_LIMIT_SCRIPT;

    static {
        RATE_LIMIT_SCRIPT = new DefaultRedisScript<>();
        RATE_LIMIT_SCRIPT.setLocation(new ClassPathResource("sendCodeRateLimit.lua"));
        RATE_LIMIT_SCRIPT.setResultType(Long.class);
    }

    private final StringRedisTemplate redisTemplate;
    private final BusinessMetrics metrics;

    public VerificationCodeRateLimiter(StringRedisTemplate redisTemplate, BusinessMetrics metrics) {
        this.redisTemplate = redisTemplate;
        this.metrics = metrics;
    }

    public void check(String phone, String clientIp) {
        Long code = redisTemplate.execute(
                RATE_LIMIT_SCRIPT,
                Arrays.asList(
                        "rate:code:cooldown:" + phone,
                        "rate:code:hour:" + phone,
                        "rate:code:ip:" + clientIp));
        if (code == null || code == 0L) {
            return;
        }
        metrics.loginRateLimited();
        if (code == 1L) {
            throw new RateLimitException("验证码发送过于频繁，请稍后再试", 60);
        }
        if (code == 2L) {
            throw new RateLimitException("该手机号今日请求过于频繁", 3600);
        }
        throw new RateLimitException("当前网络请求过于频繁", 60);
    }
}
