package com.hmdp.service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

@Service
public class UvStatisticsService {

    private static final String UV_KEY_PREFIX = "uv:";
    private static final DateTimeFormatter DATE_FORMATTER =
            DateTimeFormatter.ofPattern("yyyyMMdd");

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    public void record(String visitorId) {
        if (visitorId == null || visitorId.trim().isEmpty()) {
            return;
        }
        stringRedisTemplate.opsForHyperLogLog()
                .add(key(LocalDate.now()), visitorId);
    }

    public long count(LocalDate date) {
        Long count = stringRedisTemplate.opsForHyperLogLog().size(key(date));
        return count == null ? 0L : count;
    }

    private String key(LocalDate date) {
        return UV_KEY_PREFIX + date.format(DATE_FORMATTER);
    }
}
