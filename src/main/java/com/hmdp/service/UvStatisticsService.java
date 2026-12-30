package com.hmdp.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.concurrent.TimeUnit;

import static com.hmdp.utils.RedisConstants.UV_KEY_PREFIX;

@Service
public class UvStatisticsService {

    private static final DateTimeFormatter DATE_FORMATTER =
            DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final DefaultRedisScript<Long> RECORD_UV_SCRIPT;

    static {
        RECORD_UV_SCRIPT = new DefaultRedisScript<>();
        RECORD_UV_SCRIPT.setLocation(new ClassPathResource("recordUv.lua"));
        RECORD_UV_SCRIPT.setResultType(Long.class);
    }

    private final StringRedisTemplate stringRedisTemplate;
    private final long retentionSeconds;

    public UvStatisticsService(
            StringRedisTemplate stringRedisTemplate,
            @Value("${hmdp.uv.retention-days:400}") long retentionDays) {
        if (retentionDays <= 0) {
            throw new IllegalArgumentException("UV retention days must be greater than zero");
        }
        this.stringRedisTemplate = stringRedisTemplate;
        this.retentionSeconds = TimeUnit.DAYS.toSeconds(retentionDays);
    }

    public void record(String visitorId) {
        if (visitorId == null || visitorId.trim().isEmpty()) {
            return;
        }
        String key = key(LocalDate.now());
        stringRedisTemplate.execute(
                RECORD_UV_SCRIPT,
                Collections.singletonList(key),
                visitorId,
                String.valueOf(retentionSeconds));
    }

    public long count(LocalDate date) {
        Long count = stringRedisTemplate.opsForHyperLogLog().size(key(date));
        return count == null ? 0L : count;
    }

    private String key(LocalDate date) {
        return UV_KEY_PREFIX + date.format(DATE_FORMATTER);
    }
}
