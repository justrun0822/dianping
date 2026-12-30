package com.hmdp.utils;

import cn.hutool.json.JSONUtil;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.hmdp.config.BusinessMetrics;
import com.hmdp.entity.Shop;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CacheClientTest {

    private StringRedisTemplate redis;
    private ValueOperations<String, String> values;
    private Cache<String, Object> local;
    private BusinessMetrics metrics;
    private CacheClient cacheClient;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redis = mock(StringRedisTemplate.class);
        values = mock(ValueOperations.class);
        local = Caffeine.newBuilder().build();
        metrics = mock(BusinessMetrics.class);
        when(redis.opsForValue()).thenReturn(values);
        cacheClient = new CacheClient(redis, local, Runnable::run, metrics);
    }

    @Test
    @SuppressWarnings("unchecked")
    void localHitSkipsRedisAndDatabase() {
        Shop shop = new Shop().setId(1L).setName("local");
        local.put(RedisConstants.CACHE_SHOP_KEY + 1L, shop);
        Function<Long, Shop> database = mock(Function.class);

        Shop result = cacheClient.queryWithPassThrough(
                RedisConstants.CACHE_SHOP_KEY, 1L, Shop.class,
                database, 30L, TimeUnit.MINUTES);

        assertEquals("local", result.getName());
        verify(metrics).cacheLocalHit();
        verify(database, never()).apply(1L);
        verify(values, never()).get(anyString());
    }

    @Test
    @SuppressWarnings("unchecked")
    void coldMissUsesOneLockOwnerAndCachesDatabaseValue() {
        String key = RedisConstants.CACHE_SHOP_KEY + 2L;
        when(values.get(key)).thenReturn(null, null);
        when(values.setIfAbsent(
                eq(RedisConstants.LOCK_SHOP_KEY + 2L), anyString(),
                eq(RedisConstants.LOCK_SHOP_TTL), eq(TimeUnit.SECONDS)))
                .thenReturn(true);
        Shop fresh = new Shop().setId(2L).setName("database");
        Function<Long, Shop> database = mock(Function.class);
        when(database.apply(2L)).thenReturn(fresh);

        Shop result = cacheClient.queryWithLogicalExpire(
                RedisConstants.CACHE_SHOP_KEY, 2L, Shop.class,
                database, 30L, TimeUnit.MINUTES);

        assertEquals("database", result.getName());
        assertEquals(fresh, local.getIfPresent(key));
        verify(database, times(1)).apply(2L);
        verify(metrics).cacheDatabaseLoad();
    }

    @Test
    @SuppressWarnings("unchecked")
    void emptyValuePreventsRepeatedDatabaseFallback() {
        String key = RedisConstants.CACHE_SHOP_KEY + 404L;
        when(values.get(key)).thenReturn(null, null, "");
        when(values.setIfAbsent(
                eq(RedisConstants.LOCK_SHOP_KEY + 404L), anyString(),
                eq(RedisConstants.LOCK_SHOP_TTL), eq(TimeUnit.SECONDS)))
                .thenReturn(true);
        Function<Long, Shop> database = mock(Function.class);
        when(database.apply(404L)).thenReturn(null);

        assertNull(cacheClient.queryWithLogicalExpire(
                RedisConstants.CACHE_SHOP_KEY, 404L, Shop.class,
                database, 30L, TimeUnit.MINUTES));
        assertNull(cacheClient.queryWithLogicalExpire(
                RedisConstants.CACHE_SHOP_KEY, 404L, Shop.class,
                database, 30L, TimeUnit.MINUTES));

        verify(database, times(1)).apply(404L);
        verify(values).set(eq(key), eq(""),
                org.mockito.ArgumentMatchers.anyLong(), eq(TimeUnit.MINUTES));
    }

    @Test
    @SuppressWarnings("unchecked")
    void logicalExpiryReturnsStaleValueAndRebuildsOnce() {
        String key = RedisConstants.CACHE_SHOP_KEY + 3L;
        Shop stale = new Shop().setId(3L).setName("stale");
        RedisData data = new RedisData();
        data.setData(stale);
        data.setExpireTime(LocalDateTime.now().minusMinutes(1));
        String json = JSONUtil.toJsonStr(data);
        when(values.get(key)).thenReturn(json);
        when(values.setIfAbsent(
                eq(RedisConstants.LOCK_SHOP_KEY + 3L), anyString(),
                eq(RedisConstants.LOCK_SHOP_TTL), eq(TimeUnit.SECONDS)))
                .thenReturn(true);
        Shop fresh = new Shop().setId(3L).setName("fresh");
        Function<Long, Shop> database = mock(Function.class);
        when(database.apply(3L)).thenReturn(fresh);

        Shop result = cacheClient.queryWithLogicalExpire(
                RedisConstants.CACHE_SHOP_KEY, 3L, Shop.class,
                database, 30L, TimeUnit.MINUTES);

        assertEquals("stale", result.getName());
        assertEquals("fresh", ((Shop) local.getIfPresent(key)).getName());
        verify(database, times(1)).apply(3L);
    }

    @Test
    @SuppressWarnings("unchecked")
    void passThroughRedisHitPopulatesLocalCache() {
        String key = RedisConstants.CACHE_SHOP_KEY + 9L;
        Shop cached = new Shop().setId(9L).setName("redis-hit");
        when(values.get(key)).thenReturn(JSONUtil.toJsonStr(cached));
        Function<Long, Shop> database = mock(Function.class);

        Shop first = cacheClient.queryWithPassThrough(
                RedisConstants.CACHE_SHOP_KEY, 9L, Shop.class,
                database, 30L, TimeUnit.MINUTES);
        Shop second = cacheClient.queryWithPassThrough(
                RedisConstants.CACHE_SHOP_KEY, 9L, Shop.class,
                database, 30L, TimeUnit.MINUTES);

        assertEquals("redis-hit", first.getName());
        assertEquals("redis-hit", second.getName());
        verify(metrics).cacheRedisHit();
        verify(metrics).cacheLocalHit();
        verify(values, times(1)).get(key);
        verify(database, never()).apply(9L);
    }
}
