package com.hmdp.utils;

import cn.hutool.core.util.BooleanUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.github.benmanes.caffeine.cache.Cache;
import com.hmdp.config.BusinessMetrics;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.concurrent.Executor;
import java.util.concurrent.locks.LockSupport;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.UUID;
import java.util.Collections;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.beans.factory.annotation.Qualifier;

/**
 * 两级缓存访问工具。
 *
 * <p>本项目的店铺详情查询顺序为：
 *
 * <pre>
 * Caffeine 本地缓存 -> Redis 分布式缓存 -> MySQL
 * </pre>
 *
 * <p>这个类集中处理以下问题：
 *
 * <ul>
 *   <li>缓存穿透：数据库不存在的数据写入短期空值缓存。</li>
 *   <li>缓存击穿：热点数据使用逻辑过期、互斥锁和异步重建。</li>
 *   <li>缓存雪崩：为物理 TTL 增加随机抖动，分散失效时间。</li>
 *   <li>两级缓存：先访问 Caffeine，未命中时再访问 Redis。</li>
 * </ul>
 *
 * <p>泛型参数说明：
 *
 * <ul>
 *   <li>{@code R}：缓存中保存和返回的业务对象类型，例如 Shop。</li>
 *   <li>{@code ID}：查询参数类型，例如 Long 类型的店铺 ID。</li>
 * </ul>
 */
@Slf4j
@Component
public class CacheClient {

    /**
     * Redis 客户端，负责访问所有应用实例共享的二级缓存。
     */
    private final StringRedisTemplate stringRedisTemplate;

    /**
     * Caffeine 本地缓存。
     *
     * <p>它只属于当前 JVM 实例，访问速度比 Redis 更快，但多个后端实例之间不共享。
     */
    private final Cache<String, Object> localCache;

    /**
     * 缓存重建线程池。
     *
     * <p>逻辑过期后，Web 请求线程仍然返回旧值；数据库查询和缓存写入交给该线程池执行，
     * 从而避免缓存重建阻塞用户请求。
     */
    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT;

    static {
        UNLOCK_SCRIPT = new DefaultRedisScript<>();
        UNLOCK_SCRIPT.setLocation(new ClassPathResource("unlockByOwner.lua"));
        UNLOCK_SCRIPT.setResultType(Long.class);
    }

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

    /**
     * 写入普通缓存。
     *
     * <p>数据同时写入 Redis 和 Caffeine：
     *
     * <ol>
     *   <li>Redis 用于多实例共享。</li>
     *   <li>Caffeine 用于当前实例快速读取。</li>
     * </ol>
     *
     * @param key Redis 和 Caffeine 共用的缓存 Key
     * @param value 需要缓存的业务对象
     * @param time 基础有效期
     * @param unit 有效期单位
     */
    public void set(String key, Object value, Long time, TimeUnit unit) {
        // 随机增加不超过 20% 的 TTL，避免大量 Key 在同一时间失效造成缓存雪崩。
        long ttl = addJitter(time);
        stringRedisTemplate.opsForValue()
                .set(key, JSONUtil.toJsonStr(value), ttl, unit);
        localCache.put(key, value);
    }

    /**
     * 写入带逻辑过期时间的缓存。
     *
     * <p>逻辑过期和物理过期的职责不同：
     *
     * <ul>
     *   <li>逻辑过期：业务判断数据是否需要重建。过期后仍可返回旧值。</li>
     *   <li>物理过期：Redis 最终删除 Key，防止长期无访问的数据永久占用内存。</li>
     * </ul>
     *
     * <p>物理 TTL 大约是逻辑 TTL 的两倍，因此逻辑过期后仍有时间完成异步重建。
     */
    public void setWithLogicalExpire(
            String key,
            Object value,
            Long time,
            TimeUnit unit) {
        if (value == null) {
            // 数据库中不存在的数据不进入 Caffeine，Redis 中只保存短期空字符串。
            // 后续请求看到空字符串会直接返回，避免反复访问数据库造成缓存穿透。
            localCache.invalidate(key);
            // 缓存空值，防止缓存穿透，设置较短过期时间
            stringRedisTemplate.opsForValue().set(
                    key,
                    "",
                    addJitter(RedisConstants.CACHE_NULL_TTL),
                    TimeUnit.MINUTES);
            return;
        }

        RedisData redisData = new RedisData();
        redisData.setData(value);

        // expireTime 是业务可见的逻辑过期时间。
        long logicalSeconds = unit.toSeconds(time);
        redisData.setExpireTime(LocalDateTime.now().plusSeconds(logicalSeconds));

        // Redis 物理 TTL 必须晚于逻辑过期，否则逻辑过期方案会退化成缓存未命中。
        long physicalSeconds = addJitter(Math.max(60L, logicalSeconds * 2));
        stringRedisTemplate.opsForValue().set(
                key,
                JSONUtil.toJsonStr(redisData),
                physicalSeconds,
                TimeUnit.SECONDS);

        // 同步填充本地缓存，当前实例下次查询可直接返回。
        localCache.put(key, value);
    }

    /**
     * 删除两级缓存。
     *
     * <p>店铺更新采用 Cache Aside 模式：先更新数据库，再删除缓存。
     * 下一次查询会从数据库重新加载最新数据。
     */
    public void invalidate(String key) {
        localCache.invalidate(key);
        stringRedisTemplate.delete(key);
        stringRedisTemplate.convertAndSend(RedisConstants.CACHE_INVALIDATION_CHANNEL, key);
    }

    public void invalidateLocal(String key) {
        localCache.invalidate(key);
    }

    /**
     * 使用空值缓存解决缓存穿透的通用查询方法。
     *
     * <p>当前店铺详情主要使用 {@link #queryWithLogicalExpire}，此方法保留为通用的
     * Cache Aside 查询能力。读取顺序如下：
     *
     * <ol>
     *   <li>查询 Caffeine。</li>
     *   <li>查询 Redis。</li>
     *   <li>Redis 保存空字符串时，直接返回 null。</li>
     *   <li>Redis 完全未命中时查询数据库。</li>
     *   <li>数据库不存在则写入短期空值；存在则写入两级缓存。</li>
     * </ol>
     */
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

        // json != null 表示 Redis 中确实存在 Key，只是值为空字符串。
        // 这是数据库不存在数据的缓存标记，不应该继续查询数据库。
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

    /**
     * 使用逻辑过期解决热点 Key 缓存击穿。
     *
     * <p>核心思想是：数据逻辑过期时不立即删除，而是继续向用户返回旧数据，
     * 同时只允许一个线程异步重建缓存。这样大量并发请求不会一起访问数据库。
     *
     * <p>完整读取流程：
     *
     * <ol>
     *   <li>先查询 Caffeine，本地命中直接返回。</li>
     *   <li>本地未命中时查询 Redis。</li>
     *   <li>Redis 未命中时同步查询数据库，并初始化缓存。</li>
     *   <li>Redis 命中且未逻辑过期时，返回数据并填充 Caffeine。</li>
     *   <li>Redis 命中但已逻辑过期时，尝试获取重建锁。</li>
     *   <li>获得锁的线程异步重建缓存；所有请求都立即返回旧数据。</li>
     * </ol>
     */
    public <R, ID> R queryWithLogicalExpire(
            String keyPrefix,
            ID id,
            Class<R> type,
            Function<ID, R> dbFallback,
            Long time,
            TimeUnit unit) {
        String key = keyPrefix + id;

        // L1：进程内 Caffeine。本地命中时没有网络开销。
        Object localValue = localCache.getIfPresent(key);
        if (localValue != null) {
            metrics.cacheLocalHit();
            return type.cast(localValue);
        }

        // L2：所有应用实例共享的 Redis。
        String json = stringRedisTemplate.opsForValue().get(key);
        if (StrUtil.isBlank(json)) {
            // Redis 完全未命中，或者命中了代表不存在的空字符串。
            // 首次访问真实数据时需要同步回源，否则没有旧值可供返回。
            if (json != null) {
                return null;
            }

            return loadColdValue(key, id, dbFallback, time, unit, type);
        }

        // RedisData 同时包含业务对象和逻辑过期时间。
        RedisData redisData = JSONUtil.toBean(json, RedisData.class);
        metrics.cacheRedisHit();
        R value = JSONUtil.toBean((JSONObject) redisData.getData(), type);
        LocalDateTime expireTime = redisData.getExpireTime();

        // 保持 Redis 命中后回填 Caffeine。异步重建完成时，新值会再次覆盖该条目。
        localCache.put(key, value);

        if (expireTime.isAfter(LocalDateTime.now())) {
            // 数据仍然新鲜，直接返回。
            return value;
        }

        // 数据已逻辑过期。只有获得锁的请求负责重建，避免并发回源击穿数据库。
        String lockKey = RedisConstants.LOCK_SHOP_KEY + id;
        String lockOwner = tryLock(lockKey);
        if (lockOwner != null) {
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
                } catch (RuntimeException e) {
                    // 异步线程中的异常不会返回给调用方，因此必须记录完整日志。
                    log.error("Failed to rebuild cache, key={}", key, e);
                    metrics.cacheRebuildFailure();
                } finally {
                    unLock(lockKey, lockOwner);
                }
            });
        }

        // 无论是否获得锁，都立即返回旧值，保证热点接口的低延迟和可用性。
        return value;
    }

    /**
     * 尝试创建缓存重建锁。
     *
     * <p>{@code setIfAbsent} 对应 Redis 的 {@code SET key value NX EX}。
     * 10 秒租期用于防止重建线程异常退出后锁永久不释放。
     *
     * <p>注意：这是教学型简化锁。生产环境可使用唯一线程标识和 Lua 安全解锁，
     * 或直接使用 Redisson 的可重入锁和看门狗续期。
     */
    private String tryLock(String key) {
        String owner = UUID.randomUUID().toString();
        Boolean success = stringRedisTemplate.opsForValue()
                .setIfAbsent(key, owner, RedisConstants.LOCK_SHOP_TTL, TimeUnit.SECONDS);
        return BooleanUtil.isTrue(success) ? owner : null;
    }

    /**
     * 释放缓存重建锁。
     */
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
        // Give a timed-out waiter one final chance to become the single loader.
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
        // Availability fallback: a failed/stuck lock must not make the endpoint unavailable.
        return dbFallback.apply(id);
    }

    /**
     * 为 TTL 增加 0% 到 20% 的随机时间。
     *
     * <p>如果一批缓存同时创建但使用完全相同的 TTL，它们可能在同一时刻失效，
     * 导致大量请求同时访问数据库。随机抖动可以把失效时间分散开。
     */
    private long addJitter(long time) {
        long bound = Math.max(1L, time / 5);
        return time + ThreadLocalRandom.current().nextLong(bound + 1);
    }
}
