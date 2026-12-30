package com.hmdp.service.admin;

import com.hmdp.dto.admin.AdminShopDTOs;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.GeoOperations;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminShopAndVoucherServiceTest {

    private ShopMapper shopMapper;
    private ShopTypeMapper shopTypeMapper;
    private VoucherMapper voucherMapper;
    private SeckillVoucherMapper seckillVoucherMapper;
    private IVoucherService voucherService;
    private CacheClient cacheClient;
    private RedisBloomFilter bloomFilter;
    private ShopGeoIndexService geoIndexService;
    private StringRedisTemplate redis;
    private ValueOperations<String, String> values;
    private HashOperations<String, Object, Object> hashes;
    private GeoOperations<String, String> geoOps;
    private AdminShopAndVoucherService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        shopMapper = mock(ShopMapper.class);
        shopTypeMapper = mock(ShopTypeMapper.class);
        voucherMapper = mock(VoucherMapper.class);
        seckillVoucherMapper = mock(SeckillVoucherMapper.class);
        voucherService = mock(IVoucherService.class);
        cacheClient = mock(CacheClient.class);
        bloomFilter = mock(RedisBloomFilter.class);
        geoIndexService = mock(ShopGeoIndexService.class);
        redis = mock(StringRedisTemplate.class);
        values = mock(ValueOperations.class);
        hashes = mock(HashOperations.class);
        geoOps = mock(GeoOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(redis.opsForHash()).thenReturn(hashes);
        when(redis.opsForGeo()).thenReturn(geoOps);

        service = new AdminShopAndVoucherService(
                shopMapper, shopTypeMapper, voucherMapper, seckillVoucherMapper,
                voucherService, cacheClient, bloomFilter, geoIndexService, redis);
    }

    @Test
    void createShopConvertsFiveStarScoreAndUpdatesBloomAndGeo() {
        doAnswer(invocation -> {
            Shop shop = invocation.getArgument(0);
            shop.setId(301L);
            return 1;
        }).when(shopMapper).insert(any(Shop.class));

        AdminShopDTOs.ShopSaveRequest request = new AdminShopDTOs.ShopSaveRequest();
        request.setName("后台新开店");
        request.setTypeId(1L);
        request.setAddress("杭州市西湖区1号");
        request.setX(120.15);
        request.setY(30.30);
        request.setScore(4.7);
        request.setStatus(1);

        Long id = service.createShop(request);

        assertEquals(301L, id);
        ArgumentCaptor<Shop> captor = ArgumentCaptor.forClass(Shop.class);
        verify(shopMapper).insert(captor.capture());
        assertEquals(47, captor.getValue().getScore());
        verify(bloomFilter).addShop(301L);
        verify(geoIndexService).add(captor.getValue());
    }

    @Test
    void togglingShopStatusSyncsCacheGeoAndBloomFilterOnReenable() {
        Shop existing = new Shop().setId(5L).setTypeId(2L).setStatus(1);
        when(shopMapper.selectById(5L)).thenReturn(existing);

        service.updateShopStatus(5L, 0);

        verify(cacheClient).invalidate(RedisConstants.CACHE_SHOP_KEY + "5");
        verify(geoOps).remove(RedisConstants.SHOP_GEO_KEY + "2", "5");

        service.updateShopStatus(5L, 1);
        verify(bloomFilter).addShop(5L);
        verify(geoIndexService).add(existing);
    }

    @Test
    void deletingReferencedShopTypeIsRejectedAndSavingClearsCache() {
        when(shopTypeMapper.selectById(1L)).thenReturn(new ShopType().setId(1L).setName("美食"));
        when(shopMapper.selectCount(any())).thenReturn(3L);
        assertThrows(IllegalArgumentException.class, () -> service.deleteShopType(1L));

        AdminShopDTOs.ShopTypeSaveRequest req = new AdminShopDTOs.ShopTypeSaveRequest();
        req.setName("新分类");
        req.setSort(11);
        service.saveShopType(req);
        verify(redis).delete(RedisConstants.SHOP_TYPE_KEY);
    }

    @Test
    void closingSeckillUpdatesDatabaseAndClearsRedisKeys() {
        Voucher voucher = new Voucher().setId(99L).setStatus(1);
        SeckillVoucher seckill = new SeckillVoucher()
                .setVoucherId(99L)
                .setStock(20)
                .setBeginTime(LocalDateTime.now().minusHours(1))
                .setEndTime(LocalDateTime.now().plusHours(2));
        when(voucherMapper.selectById(99L)).thenReturn(voucher);
        when(seckillVoucherMapper.selectById(99L)).thenReturn(seckill);

        service.closeSeckill(99L);

        verify(voucherMapper).updateById(any(Voucher.class));
        verify(seckillVoucherMapper).updateById(any(SeckillVoucher.class));
        verify(redis).delete(java.util.List.of(
                RedisConstants.SECKILL_STOCK_KEY + "99",
                RedisConstants.SECKILL_WINDOW_KEY + "99"));
    }
}
