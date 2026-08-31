package com.hmdp.service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.TimeUnit;

import static com.hmdp.utils.RedisConstants.UV_KEY_PREFIX;

@Service
public class UvStatisticsService {

    private static final DateTimeFormatter DATE_FORMATTER =
            DateTimeFormatter.ofPattern("yyyyMMdd");
    private final StringRedisTemplate stringRedisTemplate;
    private final long retentionDays;

    public UvStatisticsService(
            StringRedisTemplate stringRedisTemplate,
            @Value("${hmdp.uv.retention-days:400}") long retentionDays) {
        if (retentionDays <= 0) {
            throw new IllegalArgumentException("UV retention days must be greater than zero");
        }
        this.stringRedisTemplate = stringRedisTemplate;
        this.retentionDays = retentionDays;
    }

    public void record(String visitorId) {
        if (visitorId == null || visitorId.trim().isEmpty()) {
            return;
        }
        String key = key(LocalDate.now());
        stringRedisTemplate.opsForHyperLogLog().add(key, visitorId);
        stringRedisTemplate.expire(key, retentionDays, TimeUnit.DAYS);
    }

    public long count(LocalDate date) {
        Long count = stringRedisTemplate.opsForHyperLogLog().size(key(date));
        return count == null ? 0L : count;
    }

    private String key(LocalDate date) {
        return UV_KEY_PREFIX + date.format(DATE_FORMATTER);
    }
}
