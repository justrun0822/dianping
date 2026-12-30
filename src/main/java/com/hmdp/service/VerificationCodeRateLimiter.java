package com.hmdp.service;

import com.hmdp.config.BusinessMetrics;
import com.hmdp.exception.RateLimitException;
import com.hmdp.utils.RedisConstants;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.Arrays;

@Service
public class VerificationCodeRateLimiter {

    private static final DefaultRedisScript<Long> RATE_LIMIT_SCRIPT;
    private static final DefaultRedisScript<Long> VERIFY_CODE_SCRIPT;

    static {
        RATE_LIMIT_SCRIPT = new DefaultRedisScript<>();
        RATE_LIMIT_SCRIPT.setLocation(new ClassPathResource("sendCodeRateLimit.lua"));
        RATE_LIMIT_SCRIPT.setResultType(Long.class);

        VERIFY_CODE_SCRIPT = new DefaultRedisScript<>();
        VERIFY_CODE_SCRIPT.setLocation(new ClassPathResource("loginCodeVerify.lua"));
        VERIFY_CODE_SCRIPT.setResultType(Long.class);
    }

    private final StringRedisTemplate redisTemplate;
    private final BusinessMetrics metrics;

    public VerificationCodeRateLimiter(StringRedisTemplate redisTemplate, BusinessMetrics metrics) {
        this.redisTemplate = redisTemplate;
        this.metrics = metrics;
    }

    public void check(String phone, String clientIp) {
        String safeIp = clientIp == null || clientIp.isBlank() ? "unknown" : clientIp.trim();
        Long code = redisTemplate.execute(
                RATE_LIMIT_SCRIPT,
                Arrays.asList(
                        "rate:code:cooldown:" + phone,
                        "rate:code:hour:" + phone,
                        "rate:code:ip:" + safeIp));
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

    /**
     * Atomically verifies and consumes the 6-digit SMS OTP while enforcing per-phone failure
     * lockout (5 failures invalidate the OTP for 5 minutes) and per-IP rate limiting.
     */
    public boolean verifyAndConsumeCode(String phone, String submittedCode, String clientIp) {
        String safeIp = clientIp == null || clientIp.isBlank() ? "unknown" : clientIp.trim();
        Long result = redisTemplate.execute(
                VERIFY_CODE_SCRIPT,
                Arrays.asList(
                        RedisConstants.LOGIN_CODE_KEY + phone,
                        "rate:login:fail:phone:" + phone,
                        "rate:login:ip:" + safeIp),
                submittedCode == null ? "" : submittedCode);
        if (result == null) {
            return false;
        }
        if (result == 0L) {
            return true;
        }
        if (result == 2L) {
            metrics.loginRateLimited();
            throw new RateLimitException("验证码错误次数过多，请 5 分钟后重新获取验证码", 300);
        }
        if (result == 3L) {
            metrics.loginRateLimited();
            throw new RateLimitException("当前网络登录请求过于频繁，请稍后再试", 300);
        }
        return false;
    }
}
