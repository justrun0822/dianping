package com.hmdp.service.admin;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hmdp.dto.admin.AdminShopDTOs;
import com.hmdp.dto.admin.AdminVoucherDTOs;
import com.hmdp.dto.admin.PageResultDTO;
import com.hmdp.entity.SeckillVoucher;
import com.hmdp.entity.Shop;
import com.hmdp.entity.ShopType;
import com.hmdp.entity.Voucher;
import com.hmdp.mapper.SeckillVoucherMapper;
import com.hmdp.mapper.ShopMapper;
import com.hmdp.mapper.ShopTypeMapper;
import com.hmdp.mapper.VoucherMapper;
import com.hmdp.service.IVoucherService;
import com.hmdp.service.ShopGeoIndexService;
import com.hmdp.utils.CacheClient;
import com.hmdp.utils.RedisBloomFilter;
import com.hmdp.utils.RedisConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminShopAndVoucherService {

    private static final DateTimeFormatter SPACE_DATE_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ShopMapper shopMapper;
    private final ShopTypeMapper shopTypeMapper;
    private final VoucherMapper voucherMapper;
    private final SeckillVoucherMapper seckillVoucherMapper;
    private final IVoucherService voucherService;
    private final CacheClient cacheClient;
    private final RedisBloomFilter redisBloomFilter;
    private final ShopGeoIndexService shopGeoIndexService;
    private final StringRedisTemplate stringRedisTemplate;

    // -------------------- 商户管理 --------------------

    public PageResultDTO<AdminShopDTOs.ShopView> pageShops(
            int current, int size, String keyword, Long typeId, Integer status) {
        int safeCurrent = Math.max(1, current);
        int safeSize = Math.min(100, Math.max(1, size));
        QueryWrapper<Shop> query = new QueryWrapper<>();
        if (StrUtil.isNotBlank(keyword)) {
            String trimmed = keyword.trim();
            query.and(w -> w.like("name", trimmed).or().like("address", trimmed).or().like("area", trimmed));
        }
        if (typeId != null) {
            query.eq("type_id", typeId);
        }
        if (status != null) {
            query.eq("status", status);
        }
        query.orderByDesc("id");
        Page<Shop> page = shopMapper.selectPage(new Page<>(safeCurrent, safeSize), query);
        Map<Long, String> typeNames = loadShopTypeNames();
        List<AdminShopDTOs.ShopView> records = page.getRecords().stream()
                .map(shop -> toShopView(shop, typeNames))
                .collect(Collectors.toList());
        return new PageResultDTO<>(records, page.getTotal(), page.getCurrent(), page.getSize());
    }

    public AdminShopDTOs.ShopView getShop(Long id) {
        Shop shop = shopMapper.selectById(id);
        if (shop == null) {
            throw new IllegalArgumentException("商户不存在");
        }
        return toShopView(shop, loadShopTypeNames());
    }

    @Transactional
    public Long createShop(AdminShopDTOs.ShopSaveRequest request) {
        Shop shop = new Shop()
                .setName(request.getName().trim())
                .setTypeId(request.getTypeId())
                .setImages(request.getImages() == null ? "" : request.getImages().trim())
                .setArea(request.getArea() == null ? "" : request.getArea().trim())
                .setAddress(request.getAddress().trim())
                .setX(request.getX())
                .setY(request.getY())
                .setAvgPrice(request.getAvgPrice() == null ? 0L : request.getAvgPrice())
                .setSold(0)
                .setComments(0)
                .setScore(toDbScore(request.getScore()))
                .setOpenHours(request.getOpenHours() == null ? "" : request.getOpenHours().trim())
                .setPhone(request.getPhone() == null ? "" : request.getPhone().trim())
                .setDescription(request.getDescription() == null ? "" : request.getDescription().trim())
                .setStatus(request.getStatus() == null ? 1 : request.getStatus());
        shopMapper.insert(shop);
        afterCommit(() -> {
            redisBloomFilter.addShop(shop.getId());
            if (!Integer.valueOf(0).equals(shop.getStatus())) {
                shopGeoIndexService.add(shop);
            }
        });
        return shop.getId();
    }

    @Transactional
    public void updateShop(AdminShopDTOs.ShopSaveRequest request) {
        if (request.getId() == null) {
            throw new IllegalArgumentException("商户 ID 不能为空");
        }
        Shop previous = shopMapper.selectById(request.getId());
        if (previous == null) {
            throw new IllegalArgumentException("商户不存在");
        }
        Shop updated = new Shop()
                .setId(previous.getId())
                .setName(request.getName().trim())
                .setTypeId(request.getTypeId())
                .setImages(request.getImages() == null ? previous.getImages() : request.getImages().trim())
                .setArea(request.getArea() == null ? previous.getArea() : request.getArea().trim())
                .setAddress(request.getAddress().trim())
                .setX(request.getX())
                .setY(request.getY())
                .setAvgPrice(request.getAvgPrice() == null ? previous.getAvgPrice() : request.getAvgPrice())
                .setSold(previous.getSold() == null ? 0 : previous.getSold())
                .setComments(previous.getComments() == null ? 0 : previous.getComments())
                .setScore(request.getScore() == null ? previous.getScore() : toDbScore(request.getScore()))
                .setOpenHours(request.getOpenHours() == null ? previous.getOpenHours() : request.getOpenHours().trim())
                .setPhone(request.getPhone() == null ? previous.getPhone() : request.getPhone().trim())
                .setDescription(request.getDescription() == null ? previous.getDescription() : request.getDescription().trim())
                .setStatus(request.getStatus() == null ? previous.getStatus() : request.getStatus());
        shopMapper.updateById(updated);
        afterCommit(() -> {
            cacheClient.invalidate(RedisConstants.CACHE_SHOP_KEY + updated.getId());
            if (Integer.valueOf(0).equals(updated.getStatus())) {
                removeFromGeo(previous);
            } else {
                redisBloomFilter.addShop(updated.getId());
                shopGeoIndexService.replace(previous, updated);
            }
        });
    }

    @Transactional
    public void updateShopStatus(Long id, Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new IllegalArgumentException("商户状态仅支持 0（已下架）或 1（营业中）");
        }
        Shop existing = shopMapper.selectById(id);
        if (existing == null) {
            throw new IllegalArgumentException("商户不存在");
        }
        Shop patch = new Shop().setId(id).setStatus(status);
        shopMapper.updateById(patch);
        existing.setStatus(status);
        afterCommit(() -> {
            cacheClient.invalidate(RedisConstants.CACHE_SHOP_KEY + id);
            if (status == 0) {
                removeFromGeo(existing);
            } else {
                redisBloomFilter.addShop(id);
                shopGeoIndexService.add(existing);
            }
        });
    }

    @Transactional
    public void deleteShop(Long id) {
        Shop existing = shopMapper.selectById(id);
        if (existing == null) {
            throw new IllegalArgumentException("商户不存在");
        }
        shopMapper.deleteById(id);
        afterCommit(() -> {
            cacheClient.invalidate(RedisConstants.CACHE_SHOP_KEY + id);
            removeFromGeo(existing);
        });
    }

    // -------------------- 商户分类管理 --------------------

    public List<ShopType> listShopTypes() {
        List<ShopType> list = shopTypeMapper.selectList(
                new QueryWrapper<ShopType>().orderByAsc("sort", "id"));
        list.forEach(item -> {
            if (item.getStatus() == null) {
                item.setStatus(1);
            }
        });
        return list;
    }

    @Transactional
    public Long saveShopType(AdminShopDTOs.ShopTypeSaveRequest request) {
        ShopType type = new ShopType()
                .setId(request.getId())
                .setName(request.getName().trim())
                .setIcon(request.getIcon() == null ? "" : request.getIcon().trim())
                .setSort(request.getSort() == null ? 1 : request.getSort())
                .setStatus(request.getStatus() == null ? 1 : request.getStatus());
        if (type.getId() == null) {
            shopTypeMapper.insert(type);
        } else {
            if (shopTypeMapper.selectById(type.getId()) == null) {
                throw new IllegalArgumentException("分类不存在");
            }
            shopTypeMapper.updateById(type);
        }
        afterCommit(() -> stringRedisTemplate.delete(RedisConstants.SHOP_TYPE_KEY));
        return type.getId();
    }

    @Transactional
    public void deleteShopType(Long id) {
        if (shopTypeMapper.selectById(id) == null) {
            throw new IllegalArgumentException("分类不存在");
        }
        Long referencedShops = shopMapper.selectCount(new QueryWrapper<Shop>().eq("type_id", id));
        if (referencedShops != null && referencedShops > 0L) {
            throw new IllegalArgumentException("该分类下仍有关联商户，无法删除");
        }
        shopTypeMapper.deleteById(id);
        afterCommit(() -> stringRedisTemplate.delete(RedisConstants.SHOP_TYPE_KEY));
    }

    // -------------------- 优惠券与秒杀管理 --------------------

    public PageResultDTO<AdminVoucherDTOs.VoucherView> pageVouchers(
            int current, int size, String keyword, Long shopId, Integer status, Integer type) {
        int safeCurrent = Math.max(1, current);
        int safeSize = Math.min(100, Math.max(1, size));
        QueryWrapper<Voucher> query = new QueryWrapper<>();
        if (StrUtil.isNotBlank(keyword)) {
            query.like("title", keyword.trim());
        }
        if (shopId != null) {
            query.eq("shop_id", shopId);
        }
        if (status != null) {
            query.eq("status", normalizeVoucherDbStatus(status));
        }
        if (type != null) {
            query.eq("type", type);
        }
        query.orderByDesc("id");
        Page<Voucher> page = voucherMapper.selectPage(new Page<>(safeCurrent, safeSize), query);
        Map<Long, String> shopNames = loadShopNames(page.getRecords().stream()
                .map(Voucher::getShopId).filter(Objects::nonNull).collect(Collectors.toSet()));
        List<AdminVoucherDTOs.VoucherView> records = page.getRecords().stream()
                .map(v -> new AdminVoucherDTOs.VoucherView()
                        .setId(v.getId())
                        .setShopId(v.getShopId())
                        .setShopName(shopNames.getOrDefault(v.getShopId(), "未知商户"))
                        .setTitle(v.getTitle())
                        .setSubTitle(v.getSubTitle())
                        .setRules(v.getRules())
                        .setActualValue(v.getActualValue())
                        .setPayValue(v.getPayValue())
                        .setType(v.getType() == null ? 0 : v.getType())
                        .setStatus(Integer.valueOf(1).equals(v.getStatus()) ? 1 : 0)
                        .setCreateTime(v.getCreateTime()))
                .collect(Collectors.toList());
        return new PageResultDTO<>(records, page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Transactional
    public Long saveVoucher(AdminVoucherDTOs.VoucherSaveRequest request) {
        if (shopMapper.selectById(request.getShopId()) == null) {
            throw new IllegalArgumentException("关联商户不存在");
        }
        int voucherType = request.getType() == null ? 0 : request.getType();
        int dbStatus = normalizeVoucherDbStatus(request.getStatus() == null ? 1 : request.getStatus());

        if (request.getId() == null) {
            Voucher voucher = new Voucher()
                    .setShopId(request.getShopId())
                    .setTitle(request.getTitle().trim())
                    .setSubTitle(request.getSubTitle() == null ? "" : request.getSubTitle().trim())
                    .setRules(request.getRules() == null ? "" : request.getRules().trim())
                    .setPayValue(request.getPayValue())
                    .setActualValue(request.getActualValue())
                    .setType(voucherType)
                    .setStatus(dbStatus);
            if (voucherType == 1) {
                voucher.setStock(request.getStock());
                voucher.setBeginTime(parseDateTime(request.getBeginTime(), "开始时间"));
                voucher.setEndTime(parseDateTime(request.getEndTime(), "结束时间"));
                voucherService.addSeckillVoucher(voucher);
            } else {
                voucherMapper.insert(voucher);
            }
            return voucher.getId();
        }

        Voucher existing = voucherMapper.selectById(request.getId());
        if (existing == null) {
            throw new IllegalArgumentException("优惠券不存在");
        }
        existing.setShopId(request.getShopId())
                .setTitle(request.getTitle().trim())
                .setSubTitle(request.getSubTitle() == null ? "" : request.getSubTitle().trim())
                .setRules(request.getRules() == null ? "" : request.getRules().trim())
                .setPayValue(request.getPayValue())
                .setActualValue(request.getActualValue())
                .setStatus(dbStatus);
        voucherMapper.updateById(existing);
        return existing.getId();
    }

    @Transactional
    public void updateVoucherStatus(Long id, Integer status) {
        Voucher existing = voucherMapper.selectById(id);
        if (existing == null) {
            throw new IllegalArgumentException("优惠券不存在");
        }
        int dbStatus = normalizeVoucherDbStatus(status);
        voucherMapper.updateById(new Voucher().setId(id).setStatus(dbStatus));
        if (Integer.valueOf(1).equals(existing.getType())) {
            if (dbStatus == 1) {
                SeckillVoucher seckill = seckillVoucherMapper.selectById(id);
                if (seckill != null && seckill.getStock() != null
                        && seckill.getBeginTime() != null && seckill.getEndTime() != null) {
                    syncSeckillRedisAfterCommit(id, seckill.getStock(), seckill.getBeginTime(), seckill.getEndTime());
                }
            } else {
                clearSeckillRedisAfterCommit(id, false);
            }
        }
    }

    @Transactional
    public void deleteVoucher(Long id) {
        if (voucherMapper.selectById(id) == null) {
            throw new IllegalArgumentException("优惠券不存在");
        }
        seckillVoucherMapper.deleteById(id);
        voucherMapper.deleteById(id);
        clearSeckillRedisAfterCommit(id, true);
    }

    public PageResultDTO<AdminVoucherDTOs.SeckillView> pageSeckill(
            int current, int size, String keyword, Integer status) {
        int safeCurrent = Math.max(1, current);
        int safeSize = Math.min(100, Math.max(1, size));
        LocalDateTime now = LocalDateTime.now();

        QueryWrapper<Voucher> query = new QueryWrapper<Voucher>().eq("type", 1);
        query.exists("SELECT 1 FROM tb_seckill_voucher sv WHERE sv.voucher_id = tb_voucher.id");
        if (StrUtil.isNotBlank(keyword)) {
            String like = "%" + keyword.trim() + "%";
            query.and(w -> w.like("title", keyword.trim())
                    .or()
                    .exists("SELECT 1 FROM tb_shop s WHERE s.id = tb_voucher.shop_id AND s.name LIKE {0}", like));
        }
        if (status != null) {
            if (status == 0) {
                query.ne("status", 1);
            } else if (status == 1) {
                query.eq("status", 1)
                        .exists("SELECT 1 FROM tb_seckill_voucher sv WHERE sv.voucher_id = tb_voucher.id AND (sv.end_time IS NULL OR sv.end_time >= {0})", now);
            } else if (status == 2) {
                query.eq("status", 1)
                        .exists("SELECT 1 FROM tb_seckill_voucher sv WHERE sv.voucher_id = tb_voucher.id AND sv.end_time < {0}", now);
            }
        }
        query.orderByDesc("id");

        Page<Voucher> page = voucherMapper.selectPage(new Page<>(safeCurrent, safeSize), query);
        List<Voucher> vouchers = page.getRecords();
        if (vouchers == null || vouchers.isEmpty()) {
            return new PageResultDTO<>(Collections.emptyList(), page.getTotal(), page.getCurrent(), page.getSize());
        }

        Set<Long> voucherIds = vouchers.stream().map(Voucher::getId).collect(Collectors.toSet());
        Map<Long, SeckillVoucher> seckillsById = seckillVoucherMapper.selectByIds(voucherIds).stream()
                .collect(Collectors.toMap(SeckillVoucher::getVoucherId, Function.identity()));
        Set<Long> shopIds = vouchers.stream().map(Voucher::getShopId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> shopNames = loadShopNames(shopIds);

        List<AdminVoucherDTOs.SeckillView> records = vouchers.stream()
                .filter(v -> seckillsById.containsKey(v.getId()))
                .map(v -> {
                    SeckillVoucher sv = seckillsById.get(v.getId());
                    int computedStatus = computeSeckillStatus(v, sv, now);
                    return new AdminVoucherDTOs.SeckillView()
                            .setVoucherId(sv.getVoucherId())
                            .setShopId(v.getShopId())
                            .setTitle(v.getTitle())
                            .setSubTitle(v.getSubTitle())
                            .setRules(v.getRules())
                            .setPayValue(v.getPayValue())
                            .setActualValue(v.getActualValue())
                            .setShopName(shopNames.getOrDefault(v.getShopId(), "未知商户"))
                            .setStock(sv.getStock())
                            .setBeginTime(sv.getBeginTime())
                            .setEndTime(sv.getEndTime())
                            .setStatus(computedStatus);
                })
                .collect(Collectors.toList());
        return new PageResultDTO<>(records, page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Transactional
    public Long saveSeckill(AdminVoucherDTOs.SeckillSaveRequest request) {
        if (shopMapper.selectById(request.getShopId()) == null) {
            throw new IllegalArgumentException("关联商户不存在");
        }
        LocalDateTime beginTime = parseDateTime(request.getBeginTime(), "开始时间");
        LocalDateTime endTime = parseDateTime(request.getEndTime(), "结束时间");
        if (endTime.isBefore(beginTime)) {
            throw new IllegalArgumentException("结束时间不能早于开始时间");
        }
        int dbStatus = Integer.valueOf(0).equals(request.getStatus()) ? 2 : 1;

        if (request.getVoucherId() == null) {
            Voucher voucher = new Voucher()
                    .setShopId(request.getShopId())
                    .setTitle(request.getTitle().trim())
                    .setSubTitle(StrUtil.isBlank(request.getSubTitle()) ? "限时秒杀特惠" : request.getSubTitle().trim())
                    .setRules(StrUtil.isBlank(request.getRules()) ? "限时限量，每人限购一张" : request.getRules().trim())
                    .setPayValue(request.getPayValue() == null ? 100L : request.getPayValue())
                    .setActualValue(request.getActualValue() == null ? 1000L : request.getActualValue())
                    .setType(1)
                    .setStatus(dbStatus)
                    .setStock(request.getStock())
                    .setBeginTime(beginTime)
                    .setEndTime(endTime);
            voucherService.addSeckillVoucher(voucher);
            return voucher.getId();
        }

        Long voucherId = request.getVoucherId();
        Voucher voucher = voucherMapper.selectById(voucherId);
        SeckillVoucher seckill = seckillVoucherMapper.selectById(voucherId);
        if (voucher == null || seckill == null) {
            throw new IllegalArgumentException("秒杀活动不存在");
        }
        voucher.setShopId(request.getShopId())
                .setTitle(request.getTitle().trim())
                .setStatus(dbStatus);
        if (request.getSubTitle() != null) {
            voucher.setSubTitle(request.getSubTitle().trim());
        }
        if (request.getRules() != null) {
            voucher.setRules(request.getRules().trim());
        }
        if (request.getPayValue() != null) {
            voucher.setPayValue(request.getPayValue());
        }
        if (request.getActualValue() != null) {
            voucher.setActualValue(request.getActualValue());
        }
        voucherMapper.updateById(voucher);

        seckill.setStock(request.getStock())
                .setBeginTime(beginTime)
                .setEndTime(endTime);
        seckillVoucherMapper.updateById(seckill);

        if (dbStatus == 1) {
            syncSeckillRedisAfterCommit(voucherId, request.getStock(), beginTime, endTime);
        } else {
            clearSeckillRedisAfterCommit(voucherId, false);
        }
        return voucherId;
    }

    @Transactional
    public void closeSeckill(Long voucherId) {
        Voucher voucher = voucherMapper.selectById(voucherId);
        SeckillVoucher seckill = seckillVoucherMapper.selectById(voucherId);
        if (voucher == null || seckill == null) {
            throw new IllegalArgumentException("秒杀活动不存在");
        }
        LocalDateTime closedAt = LocalDateTime.now().minusSeconds(1);
        voucherMapper.updateById(new Voucher().setId(voucherId).setStatus(2));
        if (seckill.getEndTime() == null || seckill.getEndTime().isAfter(closedAt)) {
            seckill.setEndTime(closedAt);
            seckillVoucherMapper.updateById(seckill);
        }
        clearSeckillRedisAfterCommit(voucherId, false);
    }

    // -------------------- Helpers --------------------

    private void clearSeckillRedisAfterCommit(Long voucherId, boolean removeOrderMap) {
        afterCommit(() -> {
            if (removeOrderMap) {
                stringRedisTemplate.delete(List.of(
                        RedisConstants.SECKILL_STOCK_KEY + voucherId,
                        RedisConstants.SECKILL_WINDOW_KEY + voucherId,
                        RedisConstants.SECKILL_ORDER_MAP_KEY + voucherId));
            } else {
                stringRedisTemplate.delete(List.of(
                        RedisConstants.SECKILL_STOCK_KEY + voucherId,
                        RedisConstants.SECKILL_WINDOW_KEY + voucherId));
            }
        });
    }

    private void syncSeckillRedisAfterCommit(
            Long voucherId, Integer stock, LocalDateTime beginTime, LocalDateTime endTime) {
        long beginMillis = beginTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        long endMillis = endTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        afterCommit(() -> {
            stringRedisTemplate.opsForValue().set(
                    RedisConstants.SECKILL_STOCK_KEY + voucherId, String.valueOf(stock));
            stringRedisTemplate.opsForHash().putAll(
                    RedisConstants.SECKILL_WINDOW_KEY + voucherId,
                    Map.of("beginTime", String.valueOf(beginMillis),
                            "endTime", String.valueOf(endMillis)));
        });
    }

    private int computeSeckillStatus(Voucher voucher, SeckillVoucher seckill, LocalDateTime now) {
        if (!Integer.valueOf(1).equals(voucher.getStatus())) {
            return 0; // 已关闭 / 下架
        }
        if (seckill.getEndTime() != null && now.isAfter(seckill.getEndTime())) {
            return 2; // 已结束
        }
        return 1; // 进行中 / 生效中
    }

    private int normalizeVoucherDbStatus(Integer status) {
        if (status == null || status == 1) {
            return 1; // 上架/启用
        }
        return 2; // 下架/禁用（对应 tb_voucher.status: 1上架, 2下架, 3过期）
    }

    private AdminShopDTOs.ShopView toShopView(Shop shop, Map<Long, String> typeNames) {
        double normalizedScore = shop.getScore() == null ? 0.0 : shop.getScore() / 10.0;
        return new AdminShopDTOs.ShopView()
                .setId(shop.getId())
                .setImages(shop.getImages())
                .setName(shop.getName())
                .setTypeId(shop.getTypeId())
                .setTypeName(typeNames.getOrDefault(shop.getTypeId(), "其他"))
                .setScore(normalizedScore)
                .setAvgPrice(shop.getAvgPrice())
                .setAddress(shop.getAddress())
                .setArea(shop.getArea())
                .setX(shop.getX())
                .setY(shop.getY())
                .setPhone(shop.getPhone())
                .setOpenHours(shop.getOpenHours())
                .setDescription(shop.getDescription())
                .setSold(shop.getSold())
                .setComments(shop.getComments())
                .setStatus(shop.getStatus() == null ? 1 : shop.getStatus())
                .setCreateTime(shop.getCreateTime());
    }

    private int toDbScore(Double score) {
        if (score == null) {
            return 0;
        }
        double scaled = score <= 5.0 ? score * 10.0 : score;
        return (int) Math.max(0L, Math.min(50L, Math.round(scaled)));
    }

    private Map<Long, String> loadShopTypeNames() {
        return shopTypeMapper.selectList(null).stream()
                .collect(Collectors.toMap(ShopType::getId, ShopType::getName, (a, b) -> a));
    }

    private Map<Long, String> loadShopNames(Set<Long> shopIds) {
        if (shopIds == null || shopIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return shopMapper.selectByIds(shopIds).stream()
                .collect(Collectors.toMap(Shop::getId, Shop::getName, (a, b) -> a));
    }

    private LocalDateTime parseDateTime(String raw, String fieldName) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException(fieldName + "不能为空");
        }
        String trimmed = raw.trim();
        try {
            if (trimmed.contains("T")) {
                return LocalDateTime.parse(trimmed);
            }
            return LocalDateTime.parse(trimmed, SPACE_DATE_TIME);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException(fieldName + "格式错误，应为 yyyy-MM-dd HH:mm:ss");
        }
    }

    private void removeFromGeo(Shop shop) {
        if (shop != null && shop.getId() != null && shop.getTypeId() != null) {
            stringRedisTemplate.opsForGeo().remove(
                    RedisConstants.SHOP_GEO_KEY + shop.getTypeId(), shop.getId().toString());
        }
    }

    private void afterCommit(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            runSafely(action);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                runSafely(action);
            }
        });
    }

    private void runSafely(Runnable action) {
        try {
            action.run();
        } catch (RuntimeException e) {
            log.error("Post-commit Redis sync failed in admin shop/voucher operation", e);
        }
    }
}
