package com.hmdp.config;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.TimeUnit;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import java.util.concurrent.Executor;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * Caffeine 一级缓存配置。
 *
 * <p>Caffeine 保存于当前 JVM 内存中，适合缓存高频访问的小型对象。
 * 它的读取速度高于 Redis，但不同应用实例之间不共享数据，因此 Redis 仍然是共享的二级缓存。
 */
@Configuration
public class CacheConfig {

    /**
     * 创建供 {@code CacheClient} 使用的本地缓存。
     *
     * @param maximumSize 本地最多保存的缓存条目数，超过后 Caffeine 会自动淘汰部分条目
     * @param expireMinutes 每个条目写入后的本地有效时间
     */
    @Bean
    public Cache<String, Object> localCache(
            @Value("${hmdp.cache.local-maximum-size:10000}") long maximumSize,
            @Value("${hmdp.cache.local-expire-minutes:10}") long expireMinutes) {
        return Caffeine.newBuilder()
                // 防止本地缓存无限增长造成 JVM 内存压力。
                .maximumSize(maximumSize)

                // 本地缓存只提供短时间加速，过期后会重新访问 Redis。
                .expireAfterWrite(expireMinutes, TimeUnit.MINUTES)
                .build();
    }

    @Bean("cacheRebuildExecutor")
    public Executor cacheRebuildExecutor(MeterRegistry meterRegistry) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(8);
        executor.setQueueCapacity(200);
        executor.setThreadNamePrefix("cache-rebuild-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(10);
        executor.initialize();
        meterRegistry.gauge("hmdp.cache.rebuild.queue.size", executor,
                value -> value.getThreadPoolExecutor().getQueue().size());
        meterRegistry.gauge("hmdp.cache.rebuild.active", executor,
                ThreadPoolTaskExecutor::getActiveCount);
        return executor;
    }

    @Bean("feedFanoutExecutor")
    public Executor feedFanoutExecutor(MeterRegistry meterRegistry) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("feed-fanout-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(20);
        executor.initialize();
        meterRegistry.gauge("hmdp.feed.fanout.queue.size", executor,
                value -> value.getThreadPoolExecutor().getQueue().size());
        return executor;
    }
}
