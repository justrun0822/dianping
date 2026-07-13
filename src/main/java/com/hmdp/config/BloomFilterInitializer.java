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
            // 只查询 ID，避免加载店铺图片、地址等无关字段，减少启动期间的数据库开销。
            // 避免旧版 MyBatis-Plus 在 JDK 17 下反射解析 Lambda 列名失败。
            List<Shop> shops = shopService.query()
                    .select("id")
                    .list();

            shops.forEach(shop -> redisBloomFilter.addShop(shop.getId()));

            // 全部 ID 写入成功后才设置 ready 标记。
            // 查询代码看到 ready 标记后，才会相信过滤器的“不存在”判断。
            redisBloomFilter.markShopFilterReady();
            log.info("Initialized shop Bloom filter with {} entries", shops.size());
        } catch (RuntimeException e) {
            // 初始化失败时不阻止应用启动。过滤器没有 ready 标记，查询会选择放行，
            // 保证真实店铺仍可查询，只是暂时失去防穿透能力。
            log.warn("Shop Bloom filter initialization skipped", e);
        }
    }
}
