package com.hmdp.controller;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hmdp.dto.Result;
import com.hmdp.dto.ShopRequest;
import com.hmdp.entity.Shop;
import com.hmdp.security.RequireAdminPermission;
import com.hmdp.service.IShopService;
import com.hmdp.service.ShopGeoIndexService;
import com.hmdp.utils.RedisBloomFilter;
import com.hmdp.utils.SystemConstants;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 店铺接口入口。
 *
 * <p>与缓存直接相关的接口包括：
 *
 * <ul>
 *   <li>查询店铺：进入 Bloom Filter 和两级缓存读取链路。</li>
 *   <li>新增店铺：写入数据库后把新 ID 加入 Bloom Filter。</li>
 *   <li>更新店铺：由 Service 更新数据库并删除两级缓存。</li>
 * </ul>
 */
@RestController
@RequestMapping("/shop")
@Validated
@RequiredArgsConstructor
public class ShopController {
    private final IShopService shopService;
    private final RedisBloomFilter redisBloomFilter;
    private final ShopGeoIndexService shopGeoIndexService;

    /**
     * 查询店铺详情。
     *
     * <p>Controller 不直接操作缓存，具体流程由 ShopServiceImpl 负责。
     */
    @GetMapping("/{id}")
    public Result queryShopById(@PathVariable("id") Long id)
            throws InterruptedException {
        return shopService.queryById(id);
    }

    /**
     * 新增店铺。
     *
     * <p>数据库插入成功后，需要立即将店铺 ID 加入 Bloom Filter。
     * 否则过滤器可能把新店铺误判为不存在，导致查询请求被提前拒绝。
     */
    @RequireAdminPermission("shop:list")
    @PostMapping
    public Result saveShop(@Valid @RequestBody ShopRequest request) {
        Shop shop = BeanUtil.copyProperties(request, Shop.class);
        if (shop.getImages() == null) {
            shop.setImages("");
        }
        if (shop.getSold() == null) {
            shop.setSold(0);
        }
        if (shop.getComments() == null) {
            shop.setComments(0);
        }
        if (shop.getScore() == null) {
            shop.setScore(0);
        }
        shopService.save(shop);
        redisBloomFilter.addShop(shop.getId());
        shopGeoIndexService.add(shop);
        return Result.ok(shop.getId());
    }

    /**
     * 更新店铺。
     *
     * <p>Service 内部采用 Cache Aside：先更新数据库，再删除 Caffeine 和 Redis。
     */
    @RequireAdminPermission("shop:list")
    @PutMapping
    public Result updateShop(@Valid @RequestBody ShopRequest request) {
        Shop shop = BeanUtil.copyProperties(request, Shop.class);
        return shopService.update(shop);
    }

    /**
     * 按店铺类型分页查询。
     *
     * <p>传入经纬度时使用 Redis GEO 按距离查询；不传坐标时使用 MySQL 分页。
     */
    @GetMapping("/of/type")
    public Result queryShopByType(
            @RequestParam("typeId") @NotNull Integer typeId,
            @RequestParam(value = "current", defaultValue = "1") @Min(1) @Max(500) Integer current,
            @RequestParam(value = "x", required = false) Double x,
            @RequestParam(value = "y", required = false) Double y,
            @RequestParam(value = "distance", defaultValue = "5000") @Min(100) @Max(50000) Double distance) {
        return shopService.queryShopByType(typeId, current, x, y, distance);
    }

    /**
     * 根据店铺名称模糊查询。
     *
     * <p>该接口目前直接查询 MySQL，没有进入店铺详情缓存链路。
     */
    @GetMapping("/of/name")
    public Result queryShopByName(
            @RequestParam(value = "name", required = false) String name,
            @RequestParam(value = "current", defaultValue = "1") @Min(1) @Max(500) Integer current) {
        Page<Shop> page = shopService.query()
                .and(w -> w.eq("status", 1).or().isNull("status"))
                .like(StrUtil.isNotBlank(name), "name", name)
                .page(new Page<>(current, SystemConstants.MAX_PAGE_SIZE));
        return Result.ok(page.getRecords());
    }
}
