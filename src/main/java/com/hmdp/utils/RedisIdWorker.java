package com.hmdp.utils;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

import static com.hmdp.utils.RedisConstants.INCREMENT_KEY_PREFIX;

/**
 * 分布式 ID 生成器
 * 优点：
 * - 全局唯一
 * - 趋势递增
 * - 不依赖某个数据库
 * - 支持多实例并发生成
 * - 便于分库分表
 */
@Component
@RequiredArgsConstructor
public class RedisIdWorker {
    // 开始时间戳
    private static final long BEGIN_TIMESTAMP = 1640995200L;

    // 序列号位数
    private static final int COUNT_BITS = 32;
    private final StringRedisTemplate stringRedisTemplate;

    public Long nextId(String keyPrefix) {
        // 1. 生成时间戳
        LocalDateTime now = LocalDateTime.now();
        long nowSecond = now.toEpochSecond(ZoneOffset.UTC);
        long timestamp = nowSecond - BEGIN_TIMESTAMP;

        // 2. 生成序列号
        // 2.1. 获取当前日期，精确到天
        String date = now.format(DateTimeFormatter.ofPattern("yyyy:MM:dd"));
        // Redis 的 INCR 操作是原子的，所以多个服务器同时生成 ID 时，也不会得到相同序列号。
        Long count = stringRedisTemplate.opsForValue().increment(INCREMENT_KEY_PREFIX + keyPrefix + ":" + date);


        // 3. 拼接并返回
        return timestamp << COUNT_BITS | count;
    }

}
