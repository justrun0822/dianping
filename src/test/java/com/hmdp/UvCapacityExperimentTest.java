package com.hmdp;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Opt-in capacity experiment. Run with:
 * mvn -Dhmdp.capacity=true -Dhmdp.capacity.samples=1000000 -Dtest=UvCapacityExperimentTest test
 */
@EnabledIfSystemProperty(named = "hmdp.capacity", matches = "true")
class UvCapacityExperimentTest {

    @Test
    void reportsActualHyperLogLogAndBitmapMemory() {
        int port = Integer.getInteger("hmdp.capacity.redisPort", 6380);
        int samples = Integer.getInteger("hmdp.capacity.samples", 1_000_000);
        LettuceConnectionFactory connectionFactory = new LettuceConnectionFactory("localhost", port);
        connectionFactory.afterPropertiesSet();
        StringRedisTemplate redis = new StringRedisTemplate(connectionFactory);
        redis.afterPropertiesSet();

        String suffix = String.valueOf(System.nanoTime());
        String hllKey = "experiment:uv:hll:" + suffix;
        String bitmapKey = "experiment:sign:bitmap:" + suffix;
        String setKey = "experiment:sign:set:" + suffix;
        try {
            final int batchSize = 1000;
            for (int start = 0; start < samples; start += batchSize) {
                int end = Math.min(samples, start + batchSize);
                String[] visitors = new String[end - start];
                for (int index = start; index < end; index++) {
                    visitors[index - start] = "visitor:" + index;
                }
                redis.opsForHyperLogLog().add(hllKey, visitors);
            }
            for (int day = 0; day < 365; day++) {
                redis.opsForValue().setBit(bitmapKey, day, true);
                redis.opsForSet().add(setKey, "2026-day-" + day);
            }

            long estimate = redis.opsForHyperLogLog().size(hllKey);
            double relativeError = Math.abs(estimate - samples) / (double) samples;
            Long hllBytes = memoryUsage(redis, hllKey);
            Long bitmapBytes = memoryUsage(redis, bitmapKey);
            Long setBytes = memoryUsage(redis, setKey);

            System.out.printf(
                    "CAPACITY_RESULT samples=%d estimate=%d relativeError=%.6f hllBytes=%s bitmapBytes=%s setBytes=%s%n",
                    samples, estimate, relativeError, hllBytes, bitmapBytes, setBytes);
            assertTrue(relativeError <= 0.01,
                    () -> "HyperLogLog relative error exceeded 1%: " + relativeError);
        } finally {
            redis.delete(java.util.List.of(hllKey, bitmapKey, setKey));
            connectionFactory.destroy();
        }
    }

    private Long memoryUsage(StringRedisTemplate redis, String key) {
        Object value = redis.execute((RedisCallback<Object>) connection ->
                connection.execute(
                        "MEMORY",
                        "USAGE".getBytes(StandardCharsets.UTF_8),
                        key.getBytes(StandardCharsets.UTF_8)));
        return value instanceof Number number ? number.longValue() : null;
    }
}
