package com.hmdp.security;

import com.hmdp.config.BusinessMetrics;
import com.hmdp.exception.RateLimitException;
import com.hmdp.service.admin.AdminAuthService;
import com.hmdp.service.admin.AdminLoginRateLimiter;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminPermissionAspectTest {

    @Test
    void permissionMatcherSupportsWildcardExactAndParentPrefix() {
        AdminPermissionAspect aspect = new AdminPermissionAspect(mock(AdminAuthService.class));

        assertTrue(aspect.isPermitted(List.of("*"), new String[]{"system"}));
        assertTrue(aspect.isPermitted(List.of("shop"), new String[]{"shop:list"}));
        assertTrue(aspect.isPermitted(List.of("dashboard", "blog"), new String[]{"statistics", "dashboard"}));
        assertFalse(aspect.isPermitted(List.of("dashboard", "blog"), new String[]{"system"}));
        assertFalse(aspect.isPermitted(List.of(), new String[]{"user"}));
    }

    @Test
    @SuppressWarnings("unchecked")
    void adminLoginRateLimiterBlocksLockedAccountAndRecordsMetric() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        BusinessMetrics metrics = mock(BusinessMetrics.class);
        when(redis.execute(any(DefaultRedisScript.class), anyList(), anyString())).thenReturn(1L);

        AdminLoginRateLimiter limiter = new AdminLoginRateLimiter(redis, metrics);

        RateLimitException ex = assertThrows(
                RateLimitException.class,
                () -> limiter.checkAllowed("admin", "10.0.0.1"));
        assertEquals(900L, ex.getRetryAfterSeconds());
        verify(metrics).loginRateLimited();
    }
}
