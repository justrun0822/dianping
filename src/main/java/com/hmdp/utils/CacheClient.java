package com.hmdp.utils;

import cn.hutool.core.util.BooleanUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.github.benmanes.caffeine.cache.Cache;
import com.hmdp.config.BusinessMetrics;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Function;

@Slf4j
@Component
public class CacheClient {

    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT;

    static {
        UNLOCK_SCRIPT = new DefaultRedisScript<>();
        UNLOCK_SCRIPT.setLocation(new ClassPathResource("unlockByOwner.lua"));
        UNLOCK_SCRIPT.setResultType(Long.class);
    }

    private final StringRedisTemplate stringRedisTemplate;
    private final Cache<String, Object> localCache;
    private final Executor cacheRebuildExecutor;
    private final BusinessMetrics metrics;

    public CacheClient(
            StringRedisTemplate stringRedisTemplate,
            Cache<String, Object> localCache,
            @Qualifier("cacheRebuildExecutor") Executor cacheRebuildExecutor,
            BusinessMetrics metrics) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.localCache = localCache;
        this.cacheRebuildExecutor = cacheRebuildExecutor;
        this.metrics = metrics;
    }

    public void set(String key, Object value, Long time, TimeUnit unit) {
        long ttl = addJitter(time);
        stringRedisTemplate.opsForValue()
                .set(key, JSONUtil.toJsonStr(value), ttl, unit);
        localCache.put(key, value);
    }

    public void setWithLogicalExpire(
            String key,
            Object value,
            Long time,
            TimeUnit unit) {
        if (value == null) {
            localCache.invalidate(key);
            stringRedisTemplate.opsForValue().set(
                    key,
                    "",
                    addJitter(RedisConstants.CACHE_NULL_TTL),
                    TimeUnit.MINUTES);
            return;
        }

        RedisData redisData = new RedisData();
        redisData.setData(value);

        long logicalSeconds = unit.toSeconds(time);
        redisData.setExpireTime(LocalDateTime.now().plusSeconds(logicalSeconds));

        long physicalSeconds = addJitter(Math.max(60L, logicalSeconds * 2));
        stringRedisTemplate.opsForValue().set(
                key,
                JSONUtil.toJsonStr(redisData),
                physicalSeconds,
                TimeUnit.SECONDS);

        localCache.put(key, value);
    }

    public void invalidate(String key) {
        localCache.invalidate(key);
        stringRedisTemplate.delete(key);
        stringRedisTemplate.convertAndSend(RedisConstants.CACHE_INVALIDATION_CHANNEL, key);
    }

    public void invalidateLocal(String key) {
        localCache.invalidate(key);
    }

    public <R, ID> R queryWithPassThrough(
            String keyPrefix,
            ID id,
            Class<R> type,
            Function<ID, R> dbFallback,
            Long time,
            TimeUnit unit) {
        String key = keyPrefix + id;

        Object localValue = localCache.getIfPresent(key);
        if (localValue != null) {
            metrics.cacheLocalHit();
            return type.cast(localValue);
        }

        String json = stringRedisTemplate.opsForValue().get(key);
        if (StrUtil.isNotBlank(json)) {
            metrics.cacheRedisHit();
            R value = JSONUtil.toBean(json, type);
            localCache.put(key, value);
            return value;
        }

        if (json != null) {
            return null;
        }

        metrics.cacheDatabaseLoad();
        R value = dbFallback.apply(id);
        if (value == null) {
            stringRedisTemplate.opsForValue().set(
                    key,
                    "",
                    addJitter(RedisConstants.CACHE_NULL_TTL),
                    TimeUnit.MINUTES);
            return null;
        }

        set(key, value, time, unit);
        return value;
    }

    public <R, ID> R queryWithLogicalExpire(
            String keyPrefix,
            ID id,
            Class<R> type,
            Function<ID, R> dbFallback,
            Long time,
            TimeUnit unit) {
        String key = keyPrefix + id;

        Object localValue = localCache.getIfPresent(key);
        if (localValue != null) {
            metrics.cacheLocalHit();
            return type.cast(localValue);
        }

        String json = stringRedisTemplate.opsForValue().get(key);
        if (StrUtil.isBlank(json)) {
            if (json != null) {
                return null;
            }
            return loadColdValue(key, id, dbFallback, time, unit, type);
        }

        RedisData redisData = JSONUtil.toBean(json, RedisData.class);
        metrics.cacheRedisHit();
        R value = JSONUtil.toBean((JSONObject) redisData.getData(), type);
        LocalDateTime expireTime = redisData.getExpireTime();

        if (expireTime.isAfter(LocalDateTime.now())) {
            // Only cache non-expired entries in L1 so logically stale values are not pinned for 10 min.
            localCache.put(key, value);
            return value;
        }

        String lockKey = RedisConstants.LOCK_SHOP_KEY + id;
        String lockOwner = tryLock(lockKey);
        if (lockOwner != null) {
            try {
                cacheRebuildExecutor.execute(() -> {
                    try {
                        String currentJson = stringRedisTemplate.opsForValue().get(key);
                        if (StrUtil.isNotBlank(currentJson)) {
                            RedisData current = JSONUtil.toBean(currentJson, RedisData.class);
                            if (current.getExpireTime().isAfter(LocalDateTime.now())) {
                                return;
                            }
                        }
                        R freshValue = dbFallback.apply(id);
                        setWithLogicalExpire(key, freshValue, time, unit);
                        stringRedisTemplate.convertAndSend(RedisConstants.CACHE_INVALIDATION_CHANNEL, key);
                    } catch (RuntimeException e) {
                        log.error("Failed to rebuild cache, key={}", key, e);
                        metrics.cacheRebuildFailure();
                    } finally {
                        unLock(lockKey, lockOwner);
                    }
                });
            } catch (RejectedExecutionException e) {
                unLock(lockKey, lockOwner);
                log.warn("Cache rebuild pool saturated; returning stale value for key={}", key);
                metrics.cacheRebuildFailure();
            }
        }

        return value;
    }

    private String tryLock(String key) {
        String owner = UUID.randomUUID().toString();
        Boolean success = stringRedisTemplate.opsForValue()
                .setIfAbsent(key, owner, RedisConstants.LOCK_SHOP_TTL, TimeUnit.SECONDS);
        return BooleanUtil.isTrue(success) ? owner : null;
    }

    private void unLock(String key, String owner) {
        stringRedisTemplate.execute(UNLOCK_SCRIPT, Collections.singletonList(key), owner);
    }

    private <R, ID> R loadColdValue(String key, ID id, Function<ID, R> dbFallback,
                                    Long time, TimeUnit unit, Class<R> type) {
        String lockKey = RedisConstants.LOCK_SHOP_KEY + id;
        String owner = tryLock(lockKey);
        if (owner != null) {
            try {
                String doubleChecked = stringRedisTemplate.opsForValue().get(key);
                if (StrUtil.isNotBlank(doubleChecked)) {
                    RedisData data = JSONUtil.toBean(doubleChecked, RedisData.class);
                    R cached = JSONUtil.toBean((JSONObject) data.getData(), type);
                    localCache.put(key, cached);
                    return cached;
                }
                if (doubleChecked != null) {
                    return null;
                }
                metrics.cacheDatabaseLoad();
                R value = dbFallback.apply(id);
                setWithLogicalExpire(key, value, time, unit);
                return value;
            } finally {
                unLock(lockKey, owner);
            }
        }

        for (int attempt = 0; attempt < 6; attempt++) {
            long waitMillis = Math.min(200L, 25L << attempt);
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(waitMillis));
            String rebuilt = stringRedisTemplate.opsForValue().get(key);
            if (StrUtil.isNotBlank(rebuilt)) {
                RedisData data = JSONUtil.toBean(rebuilt, RedisData.class);
                R value = JSONUtil.toBean((JSONObject) data.getData(), type);
                localCache.put(key, value);
                return value;
            }
            if (rebuilt != null) {
                return null;
            }
        }
        String retryOwner = tryLock(lockKey);
        if (retryOwner != null) {
            try {
                String rebuilt = stringRedisTemplate.opsForValue().get(key);
                if (StrUtil.isNotBlank(rebuilt)) {
                    RedisData data = JSONUtil.toBean(rebuilt, RedisData.class);
                    R value = JSONUtil.toBean((JSONObject) data.getData(), type);
                    localCache.put(key, value);
                    return value;
                }
                if (rebuilt != null) {
                    return null;
                }
                metrics.cacheDatabaseLoad();
                R value = dbFallback.apply(id);
                setWithLogicalExpire(key, value, time, unit);
                return value;
            } finally {
                unLock(lockKey, retryOwner);
            }
        }
        metrics.cacheColdWaitTimeout();
        metrics.cacheDatabaseLoad();
        return dbFallback.apply(id);
    }

    private long addJitter(long time) {
        long bound = Math.max(1L, time / 5);
        return time + ThreadLocalRandom.current().nextLong(bound + 1);
    }
}
