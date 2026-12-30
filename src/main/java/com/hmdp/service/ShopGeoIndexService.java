package com.hmdp.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.hmdp.entity.Shop;
import com.hmdp.mapper.ShopMapper;
import com.hmdp.utils.DistributedLockManager;
import com.hmdp.utils.RedisConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** Rebuildable Redis GEO projection backed by the MySQL shop table. */
@Slf4j
@Service
@Order(3)
@RequiredArgsConstructor
public class ShopGeoIndexService implements ApplicationRunner {

    private static final String REBUILD_LOCK = "lock:index:shop-geo:rebuild";
    private final ShopMapper shopMapper;
    private final StringRedisTemplate redisTemplate;
    private final DistributedLockManager lockManager;

    @Override
    public void run(ApplicationArguments args) {
        try {
            rebuild();
        } catch (RuntimeException e) {
            log.warn("Shop GEO rebuild skipped", e);
        }
    }

    public void rebuild() {
        RLock lock = lockManager.getLock(REBUILD_LOCK);
        if (!lock.tryLock()) {
            return;
        }
        String runId = UUID.randomUUID().toString();
        Map<Long, String> temporaryKeys = new HashMap<>();
        Set<Long> typeIds = new HashSet<>();
        try {
            long lastId = 0L;
            final int batchSize = 1000;
            while (true) {
                List<Shop> batch = shopMapper.selectList(new QueryWrapper<Shop>()
                        .select("id", "type_id", "x", "y", "status")
                        .and(w -> w.eq("status", 1).or().isNull("status"))
                        .gt("id", lastId)
                        .orderByAsc("id")
                        .last("limit " + batchSize));
                if (batch.isEmpty()) {
                    break;
                }
                Map<Long, List<Shop>> byType = new HashMap<>();
                for (Shop shop : batch) {
                    if (hasCoordinates(shop)) {
                        byType.computeIfAbsent(shop.getTypeId(), ignored -> new ArrayList<>())
                                .add(shop);
                    }
                }
                byType.forEach((typeId, shops) -> {
                    typeIds.add(typeId);
                    String temporaryKey = temporaryKeys.computeIfAbsent(
                            typeId,
                            ignored -> RedisConstants.SHOP_GEO_KEY + typeId + ":building:" + runId);
                    for (Shop shop : shops) {
                        redisTemplate.opsForGeo().add(
                                temporaryKey,
                                new Point(shop.getX(), shop.getY()),
                                shop.getId().toString());
                    }
                    redisTemplate.expire(temporaryKey, 10, TimeUnit.MINUTES);
                });
                lastId = batch.get(batch.size() - 1).getId();
                if (batch.size() < batchSize) {
                    break;
                }
            }

            Set<String> previousTypes = redisTemplate.opsForSet()
                    .members(RedisConstants.SHOP_GEO_TYPES_KEY);
            for (Map.Entry<Long, String> entry : temporaryKeys.entrySet()) {
                redisTemplate.persist(entry.getValue());
                redisTemplate.rename(
                        entry.getValue(), RedisConstants.SHOP_GEO_KEY + entry.getKey());
            }
            temporaryKeys.clear();
            if (previousTypes != null) {
                for (String previousType : previousTypes) {
                    if (!typeIds.contains(Long.valueOf(previousType))) {
                        redisTemplate.delete(RedisConstants.SHOP_GEO_KEY + previousType);
                    }
                }
            }
            redisTemplate.delete(RedisConstants.SHOP_GEO_TYPES_KEY);
            if (!typeIds.isEmpty()) {
                redisTemplate.opsForSet().add(
                        RedisConstants.SHOP_GEO_TYPES_KEY,
                        typeIds.stream().map(String::valueOf).toArray(String[]::new));
            }
            log.info("Rebuilt shop GEO projection, types={}", typeIds.size());
        } finally {
            if (!temporaryKeys.isEmpty()) {
                redisTemplate.delete(temporaryKeys.values());
            }
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    public void add(Shop shop) {
        if (!hasCoordinates(shop) || Integer.valueOf(0).equals(shop.getStatus())) {
            return;
        }
        redisTemplate.opsForGeo().add(
                RedisConstants.SHOP_GEO_KEY + shop.getTypeId(),
                new Point(shop.getX(), shop.getY()),
                shop.getId().toString());
        redisTemplate.opsForSet().add(
                RedisConstants.SHOP_GEO_TYPES_KEY, shop.getTypeId().toString());
    }

    public void replace(Shop previous, Shop current) {
        if (previous != null && previous.getTypeId() != null) {
            redisTemplate.opsForGeo().remove(
                    RedisConstants.SHOP_GEO_KEY + previous.getTypeId(),
                    previous.getId().toString());
        }
        add(current);
    }

    private boolean hasCoordinates(Shop shop) {
        return shop != null && shop.getId() != null && shop.getTypeId() != null
                && shop.getX() != null && shop.getY() != null;
    }
}
