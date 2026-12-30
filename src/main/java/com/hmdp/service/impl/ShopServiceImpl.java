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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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

@Service
@RequiredArgsConstructor
@Slf4j
public class ShopServiceImpl extends ServiceImpl<ShopMapper, Shop>
        implements IShopService {

    private final StringRedisTemplate stringRedisTemplate;
    private final CacheClient cacheClient;
    private final RedisBloomFilter redisBloomFilter;
    private final ShopGeoIndexService shopGeoIndexService;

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

    public void saveShop2Redis(Long id, Long expireSeconds)
            throws InterruptedException {
        Shop shop = getById(id);
        Thread.sleep(200);

        RedisData redisData = new RedisData();
        redisData.setData(shop);
        redisData.setExpireTime(LocalDateTime.now().plusSeconds(expireSeconds));

        stringRedisTemplate.opsForValue().set(
                CACHE_SHOP_KEY + id,
                JSONUtil.toJsonStr(redisData));
    }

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
                if (updated != null && !Integer.valueOf(0).equals(updated.getStatus())) {
                    redisBloomFilter.addShop(id);
                }
                try {
                    shopGeoIndexService.replace(previous, updated);
                } catch (RuntimeException e) {
                    log.error("Failed to update shop GEO projection, shopId={}", id, e);
                }
            }
        });
        return Result.ok();
    }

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

        long from = (long) (current - 1) * SystemConstants.DEFAULT_PAGE_SIZE;
        long end = (long) current * SystemConstants.DEFAULT_PAGE_SIZE;
        String key = SHOP_GEO_KEY + typeId;

        GeoResults<RedisGeoCommands.GeoLocation<String>> results =
                stringRedisTemplate.opsForGeo().search(
                        key,
                        GeoReference.fromCoordinate(x, y),
                        new Distance(distance == null || distance <= 0 ? 5000D : distance),
                        RedisGeoCommands.GeoSearchCommandArgs
                                .newGeoSearchArgs()
                                .includeDistance()
                                .sortAscending()
                                .limit(end));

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
