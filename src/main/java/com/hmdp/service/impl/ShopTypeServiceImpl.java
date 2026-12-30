package com.hmdp.service.impl;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.dto.Result;
import com.hmdp.entity.ShopType;
import com.hmdp.mapper.ShopTypeMapper;
import com.hmdp.service.IShopTypeService;
import com.hmdp.utils.RedisConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * <p>
 *  服务实现类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@Service
@RequiredArgsConstructor
public class ShopTypeServiceImpl extends ServiceImpl<ShopTypeMapper, ShopType> implements IShopTypeService {
    private final StringRedisTemplate stringRedisTemplate;

    @Override
    public Result querySort() {
        List<String> shopTypeJson = stringRedisTemplate.opsForList().range(RedisConstants.SHOP_TYPE_KEY, 0, -1);
        if (shopTypeJson != null && !shopTypeJson.isEmpty()) {
            List<ShopType> shopTypes = shopTypeJson.stream()
                    .map(shopType -> JSONUtil.toBean(shopType, ShopType.class))
                    .collect(Collectors.toList());
            return Result.ok(shopTypes);
        }
        List<ShopType> shopTypes = query()
                .and(w -> w.eq("status", 1).or().isNull("status"))
                .orderByAsc("sort")
                .list();
        if (shopTypes == null || shopTypes.isEmpty()) {
            return Result.fail("没有分类数据");
        }
        List<String> serialized = shopTypes.stream()
                .map(JSONUtil::toJsonStr)
                .collect(Collectors.toList());
        String temporaryKey = RedisConstants.SHOP_TYPE_KEY + "building:" + UUID.randomUUID();
        long ttlSeconds = TimeUnit.MINUTES.toSeconds(RedisConstants.SHOP_TYPE_LONG)
                + ThreadLocalRandom.current().nextLong(61L);
        try {
            stringRedisTemplate.opsForList().rightPushAll(temporaryKey, serialized);
            stringRedisTemplate.expire(temporaryKey, ttlSeconds, TimeUnit.SECONDS);
            stringRedisTemplate.rename(temporaryKey, RedisConstants.SHOP_TYPE_KEY);
        } catch (RuntimeException e) {
            stringRedisTemplate.delete(temporaryKey);
            throw e;
        }
        return Result.ok(shopTypes);
    }
}
