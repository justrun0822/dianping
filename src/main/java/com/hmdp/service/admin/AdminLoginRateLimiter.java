package com.hmdp.service.admin;

import com.hmdp.config.BusinessMetrics;
import com.hmdp.exception.RateLimitException;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AdminLoginRateLimiter {

    private static final String ACCOUNT_PREFIX = "rate:admin:login:acct:";
    private static final String IP_PREFIX = "rate:admin:login:ip:";
    private static final DefaultRedisScript<Long> SCRIPT;

    static {
        SCRIPT = new DefaultRedisScript<>();
        SCRIPT.setLocation(new ClassPathResource("adminLoginRateLimit.lua"));
        SCRIPT.setResultType(Long.class);
    }

    private final StringRedisTemplate redisTemplate;
    private final BusinessMetrics metrics;

    public AdminLoginRateLimiter(StringRedisTemplate redisTemplate, BusinessMetrics metrics) {
        this.redisTemplate = redisTemplate;
        this.metrics = metrics;
    }

    public void checkAllowed(String username, String clientIp) {
        String safeUser = username == null ? "" : username.trim().toLowerCase();
        String safeIp = clientIp == null ? "unknown" : clientIp.trim();
        Long code = redisTemplate.execute(
                SCRIPT,
                List.of(ACCOUNT_PREFIX + safeUser, IP_PREFIX + safeIp),
                "check");
        if (code == null || code == 0L) {
            return;
        }
        metrics.loginRateLimited();
        if (code == 1L) {
            throw new RateLimitException("登录失败次数过多，该账号已暂时锁定 15 分钟", 900);
        }
        throw new RateLimitException("当前网络登录请求过于频繁，请稍后再试", 300);
    }

    public void recordFailure(String username, String clientIp) {
        String safeUser = username == null ? "" : username.trim().toLowerCase();
        String safeIp = clientIp == null ? "unknown" : clientIp.trim();
        redisTemplate.execute(
                SCRIPT,
                List.of(ACCOUNT_PREFIX + safeUser, IP_PREFIX + safeIp),
                "record");
    }

    public void clearAccountFailures(String username) {
        if (username == null || username.isBlank()) {
            return;
        }
        redisTemplate.delete(ACCOUNT_PREFIX + username.trim().toLowerCase());
    }
}
