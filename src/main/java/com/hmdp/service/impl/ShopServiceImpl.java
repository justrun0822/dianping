package com.hmdp.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.dto.Result;
import com.hmdp.entity.Shop;
import com.hmdp.mapper.ShopMapper;
import com.hmdp.service.IShopService;
import com.hmdp.service.ShopGeoIndexService;
import com.hmdp.utils.CacheClient;
import com.hmdp.utils.RedisBloomFilter;
import com.hmdp.utils.RedisData;
import com.hmdp.utils.SystemConstants;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResult;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.domain.geo.GeoReference;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static com.hmdp.utils.RedisConstants.CACHE_SHOP_KEY;
import static com.hmdp.utils.RedisConstants.CACHE_SHOP_TTL;
import static com.hmdp.utils.RedisConstants.SHOP_GEO_KEY;

/**
 * 店铺业务服务。
 *
 * <p>缓存相关的核心调用链为：
 *
 * <pre>
 * ShopController
 *   -> ShopServiceImpl.queryById
 *   -> RedisBloomFilter
 *   -> CacheClient
 *   -> Caffeine / Redis / MySQL
 * </pre>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ShopServiceImpl extends ServiceImpl<ShopMapper, Shop>
        implements IShopService {

    /**
     * Redis GEO 查询和缓存预热工具使用的 Redis 客户端。
     */
    private final StringRedisTemplate stringRedisTemplate;

    /**
     * 封装 Caffeine、Redis、逻辑过期和缓存重建的两级缓存客户端。
     */
    private final CacheClient cacheClient;

    /**
     * 店铺 ID 布隆过滤器，用于在查询缓存之前拦截一定不存在的 ID。
     */
    private final RedisBloomFilter redisBloomFilter;
    private final ShopGeoIndexService shopGeoIndexService;

    /**
     * 根据 ID 查询店铺详情。
     *
     * <p>防护顺序：
     *
     * <ol>
     *   <li>Bloom Filter 拦截一定不存在的 ID，解决大部分缓存穿透。</li>
     *   <li>CacheClient 查询 Caffeine 和 Redis。</li>
     *   <li>缓存未命中时使用 {@code this::getById} 回源 MySQL。</li>
     *   <li>热点数据逻辑过期时返回旧值并异步重建，解决缓存击穿。</li>
     * </ol>
     */
    @Override
    public Result queryById(Long id) {
        if (!redisBloomFilter.mightContainShop(id)) {
            return Result.fail("店铺不存在！");
        }

        Shop shop = cacheClient.queryWithLogicalExpire(
                CACHE_SHOP_KEY,
                id,
                Shop.class,
                this::getById,
                CACHE_SHOP_TTL,
                TimeUnit.MINUTES);

        if (shop == null || Integer.valueOf(0).equals(shop.getStatus())) {
            return Result.fail("店铺不存在！");
        }
        return Result.ok(shop);
    }

    /**
     * 手动预热单个店铺的逻辑过期缓存。
     *
     * <p>该方法主要由数据初始化测试使用。正常在线查询会由 CacheClient 自动完成回源和写入。
     *
     * @param id            店铺 ID
     * @param expireSeconds 逻辑过期秒数
     */
    public void saveShop2Redis(Long id, Long expireSeconds)
            throws InterruptedException {
        Shop shop = getById(id);

        // 保留原项目中的延迟，用于学习和测试缓存重建期间的并发行为。
        Thread.sleep(200);

        RedisData redisData = new RedisData();
        redisData.setData(shop);
        redisData.setExpireTime(
                LocalDateTime.now().plusSeconds(expireSeconds));

        stringRedisTemplate.opsForValue().set(
                CACHE_SHOP_KEY + id,
                JSONUtil.toJsonStr(redisData));
    }

    /**
     * 更新店铺并删除两级缓存。
     *
     * <p>这里使用 Cache Aside 写策略：
     *
     * <ol>
     *   <li>先更新 MySQL，让数据库成为最新数据源。</li>
     *   <li>再删除 Caffeine 和 Redis，不直接修改缓存。</li>
     *   <li>下一次查询从 MySQL 读取最新数据并重新建立缓存。</li>
     * </ol>
     *
     * <p>这种方案提供最终一致性，适合店铺信息这类允许短暂旧读的业务。
     */
    @Override
    @Transactional
    public Result update(Shop shop) {
        Long id = shop.getId();
        if (id == null) {
            return Result.fail("店铺 ID 不能为空");
        }

        Shop previous = getById(id);
        updateById(shop);
        Shop updated = getById(id);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                cacheClient.invalidate(CACHE_SHOP_KEY + id);
                try {
                    shopGeoIndexService.replace(previous, updated);
                } catch (RuntimeException e) {
                    log.error("Failed to update shop GEO projection, shopId={}", id, e);
                }
            }
        });
        return Result.ok();
    }

    /**
     * 按类型查询店铺。
     *
     * <p>未传坐标时使用 MySQL 普通分页；传入坐标时使用 Redis GEO 查询 5 公里内店铺，
     * 再从 MySQL 批量读取完整店铺信息。
     */
    @Override
    public Result queryShopByType(
            Integer typeId,
            Integer current,
            Double x,
            Double y,
            Double distance) {
        if (x == null || y == null) {
            Page<Shop> page = query()
                    .eq("type_id", typeId)
                    .and(w -> w.eq("status", 1).or().isNull("status"))
                    .page(new Page<>(
                            current,
                            SystemConstants.DEFAULT_PAGE_SIZE));
            return Result.ok(page.getRecords());
        }

        int from = (current - 1) * SystemConstants.DEFAULT_PAGE_SIZE;
        int end = current * SystemConstants.DEFAULT_PAGE_SIZE;
        String key = SHOP_GEO_KEY + typeId;

        GeoResults<RedisGeoCommands.GeoLocation<String>> results =
                stringRedisTemplate.opsForGeo().search(
                        key,                              // Redis Key：shop:geo:{typeId}
                        GeoReference.fromCoordinate(x, y),// 查询中心的经纬度
                        new Distance(distance == null || distance <= 0 ? 5000D : distance), // 搜索半径（米）
                        RedisGeoCommands.GeoSearchCommandArgs
                                .newGeoSearchArgs()
                                .includeDistance()         // 返回店铺与中心点的距离
                                .sortAscending()           // 按距离从近到远排序
                                .limit(end));              // 最多返回 end 条

        if (results == null) {
            return Result.ok(Collections.emptyList());
        }

        List<GeoResult<RedisGeoCommands.GeoLocation<String>>> geoResults =
                results.getContent();
        if (geoResults.size() <= from) {
            return Result.ok(Collections.emptyList());
        }

        List<Long> ids = new ArrayList<>(geoResults.size());
        Map<String, Distance> distanceMap = new HashMap<>(geoResults.size());

        geoResults.stream().skip(from).forEach(result -> {
            String shopId = result.getContent().getName();
            ids.add(Long.valueOf(shopId));
            distanceMap.put(shopId, result.getDistance());
        });

        // FIELD 函数保持 MySQL 返回顺序与 Redis GEO 的距离顺序一致。
        String idStr = StrUtil.join(",", ids);
        List<Shop> shops = query()
                .in("id", ids)
                .and(w -> w.eq("status", 1).or().isNull("status"))
                .last("order by field(id," + idStr + ")")
                .list();

        for (Shop shop : shops) {
            Distance shopDistance = distanceMap.get(shop.getId().toString());
            shop.setDistance(shopDistance.getValue());
        }
        return Result.ok(shops);
    }
}
