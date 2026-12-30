package com.hmdp.service;

import com.hmdp.utils.RedisConstants;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.concurrent.TimeUnit;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class UvStatisticsServiceTest {

    @Test
    void recordExecutesSingleLuaScriptWithRetentionSeconds() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        UvStatisticsService service = new UvStatisticsService(redis, 400L);

        service.record("user:42");

        String expectedKey = RedisConstants.UV_KEY_PREFIX
                + LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        verify(redis).execute(
                any(DefaultRedisScript.class),
                eq(Collections.singletonList(expectedKey)),
                eq("user:42"),
                eq(String.valueOf(TimeUnit.DAYS.toSeconds(400L))));
    }

    @Test
    void blankVisitorIdIsIgnored() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        UvStatisticsService service = new UvStatisticsService(redis, 400L);

        service.record("   ");

        verifyNoInteractions(redis);
    }
}
