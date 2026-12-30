package com.hmdp.config;

import com.hmdp.entity.Shop;
import com.hmdp.service.IShopService;
import com.hmdp.utils.RedisBloomFilter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import java.util.List;
import java.util.ArrayList;

/**
 * 应用启动时初始化店铺布隆过滤器。
 *
 * <p>如果不进行全量初始化，过滤器中的位图为空，所有已有店铺都会被误判为不存在。
 * 因此启动阶段需要从 MySQL 读取全部店铺 ID，并依次写入 Redis Bitmap。
 */
@Slf4j
@Component
@Order(2)
@RequiredArgsConstructor
public class BloomFilterInitializer implements ApplicationRunner {
    private final IShopService shopService;
    private final RedisBloomFilter redisBloomFilter;

    /**
     * Spring Boot 完成 Bean 初始化后自动执行。
     */
    @Override
    public void run(ApplicationArguments args) {
        try {
            List<Long> shopIds = new ArrayList<>();
            long lastId = 0L;
            final int batchSize = 1000;
            while (true) {
                List<Shop> batch = shopService.query()
                        .select("id")
                        .and(w -> w.eq("status", 1).or().isNull("status"))
                        .gt("id", lastId)
                        .orderByAsc("id")
                        .last("limit " + batchSize)
                        .list();
                if (batch.isEmpty()) {
                    break;
                }
                batch.forEach(shop -> shopIds.add(shop.getId()));
                lastId = batch.get(batch.size() - 1).getId();
                if (batch.size() < batchSize) {
                    break;
                }
            }

            boolean rebuilt = redisBloomFilter.rebuildShopFilter(shopIds);
            log.info("Shop Bloom filter rebuild {}, entries={}",
                    rebuilt ? "completed" : "skipped because another instance owns the lock",
                    shopIds.size());
        } catch (RuntimeException e) {
            // 初始化失败时不阻止应用启动。过滤器没有 ready 标记，查询会选择放行，
            // 保证真实店铺仍可查询，只是暂时失去防穿透能力。
            log.warn("Shop Bloom filter initialization skipped", e);
        }
    }
}
