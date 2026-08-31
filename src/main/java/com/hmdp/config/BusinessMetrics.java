package com.hmdp.config;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

/** Centralizes counters for security, cache and seckill recovery paths. */
@Component
public class BusinessMetrics {
    private final Counter loginRateLimited;
    private final Counter cacheLocalHit;
    private final Counter cacheRedisHit;
    private final Counter cacheDatabaseLoad;
    private final Counter cacheRebuildFailure;
    private final Counter cacheColdWaitTimeout;
    private final Counter mqRetryExhausted;
    private final Counter mqDeadLetter;
    private final Counter seckillCompensation;
    private final Counter seckillLockBusy;

    public BusinessMetrics(MeterRegistry registry) {
        loginRateLimited = registry.counter("hmdp.login.rate_limited");
        cacheLocalHit = registry.counter("hmdp.cache.hit", "level", "local");
        cacheRedisHit = registry.counter("hmdp.cache.hit", "level", "redis");
        cacheDatabaseLoad = registry.counter("hmdp.cache.load", "source", "database");
        cacheRebuildFailure = registry.counter("hmdp.cache.rebuild.failure");
        cacheColdWaitTimeout = registry.counter("hmdp.cache.cold_wait.timeout");
        mqRetryExhausted = registry.counter("hmdp.seckill.mq.retry_exhausted");
        mqDeadLetter = registry.counter("hmdp.seckill.mq.dead_letter");
        seckillCompensation = registry.counter("hmdp.seckill.compensation");
        seckillLockBusy = registry.counter("hmdp.seckill.lock.busy");
    }

    public void loginRateLimited() { loginRateLimited.increment(); }
    public void cacheLocalHit() { cacheLocalHit.increment(); }
    public void cacheRedisHit() { cacheRedisHit.increment(); }
    public void cacheDatabaseLoad() { cacheDatabaseLoad.increment(); }
    public void cacheRebuildFailure() { cacheRebuildFailure.increment(); }
    public void cacheColdWaitTimeout() { cacheColdWaitTimeout.increment(); }
    public void mqRetryExhausted() { mqRetryExhausted.increment(); }
    public void mqDeadLetter() { mqDeadLetter.increment(); }
    public void seckillCompensation() { seckillCompensation.increment(); }
    public void seckillLockBusy() { seckillLockBusy.increment(); }
}
