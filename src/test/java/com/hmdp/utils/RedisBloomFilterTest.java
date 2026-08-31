package com.hmdp.utils;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.serializer.RedisSerializer;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RedisBloomFilterTest {

    private StringRedisTemplate redis;
    private ValueOperations<String, String> values;
    private RedisBloomFilter bloomFilter;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redis = mock(StringRedisTemplate.class);
        values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(redis.getStringSerializer()).thenReturn(RedisSerializer.string());
        bloomFilter = new RedisBloomFilter(redis, 1000L, 0.01D);
    }

    @Test
    void missingReadyMarkerFailsOpen() {
        when(redis.hasKey(RedisConstants.SHOP_BLOOM_READY_KEY)).thenReturn(false);

        assertTrue(bloomFilter.mightContainShop(42L));

        verify(values, never()).getBit(anyString(), anyLong());
    }

    @Test
    void rebuildWritesTemporaryBitmapBeforeAtomicSwap() {
        when(values.setIfAbsent(
                eq(RedisConstants.SHOP_BLOOM_REBUILD_LOCK), anyString(),
                eq(5L), eq(TimeUnit.MINUTES))).thenReturn(true);

        assertTrue(bloomFilter.rebuildShopFilter(List.of(1L, 2L, 3L)));

        verify(values).set(
                eq(RedisConstants.SHOP_BLOOM_BUILDING_KEY),
                startsWith(RedisConstants.SHOP_BLOOM_KEY + ":building:"),
                eq(5L), eq(TimeUnit.MINUTES));
        verify(redis).delete(RedisConstants.SHOP_BLOOM_READY_KEY);
        verify(redis).executePipelined(
                org.mockito.ArgumentMatchers.any(RedisCallback.class));
    }
}
