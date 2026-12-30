package com.hmdp.service;

import com.hmdp.dto.Result;
import com.hmdp.dto.UserDTO;
import com.hmdp.dto.UserStatsDTO;
import com.hmdp.entity.Blog;
import com.hmdp.entity.Shop;
import com.hmdp.mapper.BlogMapper;
import com.hmdp.mapper.FollowMapper;
import com.hmdp.service.impl.ShopServiceImpl;
import com.hmdp.utils.CacheClient;
import com.hmdp.utils.DistributedLockManager;
import com.hmdp.utils.RedisBloomFilter;
import com.hmdp.utils.UserHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserStatsAndStatusFilterTest {

    @AfterEach
    void tearDown() {
        UserHolder.removeUser();
    }

    @Test
    void userStatsAggregatesFollowsLikesAndMonthSignPoints() {
        UserDTO user = new UserDTO();
        user.setId(7L);
        UserHolder.saveUser(user);

        FollowMapper followMapper = mock(FollowMapper.class);
        BlogMapper blogMapper = mock(BlogMapper.class);
        IUserService userService = mock(IUserService.class);

        when(followMapper.selectCount(any())).thenReturn(4L, 9L);
        when(blogMapper.selectList(any())).thenReturn(List.of(
                new Blog().setLiked(10),
                new Blog().setLiked(15)));
        when(userService.signMonthDays()).thenReturn(Result.ok(List.of(1, 2, 3)));

        UserStatsService service = new UserStatsService(followMapper, blogMapper, userService);
        UserStatsDTO stats = service.currentUserStats();

        assertEquals(4L, stats.getFollowingCount());
        assertEquals(9L, stats.getFansCount());
        assertEquals(25L, stats.getLikedTotal());
        assertEquals(3, stats.getMonthSignCount());
        assertEquals(15, stats.getMonthPoints());
    }

    @Test
    @SuppressWarnings("unchecked")
    void rejectedBlogIsRemovedFromHotRanksInsteadOfScored() {
        BlogMapper blogMapper = mock(BlogMapper.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ZSetOperations<String, String> zSet = mock(ZSetOperations.class);
        when(redis.opsForZSet()).thenReturn(zSet);
        when(blogMapper.selectById(99L)).thenReturn(
                new Blog().setId(99L).setStatus(2).setCreateTime(LocalDateTime.now()));

        BlogHotRankService hotRankService = new BlogHotRankService(
                blogMapper, redis, mock(DistributedLockManager.class));
        hotRankService.refreshBlogScore(99L);

        LocalDate today = LocalDate.now();
        verify(zSet).remove(hotRankService.rankKey(BlogHotRankService.ResultType.DAY, today), "99");
        verify(zSet).remove(hotRankService.rankKey(BlogHotRankService.ResultType.WEEK, today), "99");
        verify(zSet).remove(hotRankService.rankKey(BlogHotRankService.ResultType.MONTH, today), "99");
        verify(zSet, never()).add(anyString(), anyString(), any(Double.class));
    }

    @Test
    void disabledShopIsNotReturnedByQueryById() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        CacheClient cacheClient = mock(CacheClient.class);
        RedisBloomFilter bloomFilter = mock(RedisBloomFilter.class);
        ShopGeoIndexService geoService = mock(ShopGeoIndexService.class);
        when(bloomFilter.mightContainShop(12L)).thenReturn(true);
        when(cacheClient.queryWithLogicalExpire(anyString(), eq(12L), eq(Shop.class), any(), anyLong(), any()))
                .thenReturn(new Shop().setId(12L).setName("已下架店铺").setStatus(0));

        ShopServiceImpl shopService = new ShopServiceImpl(redis, cacheClient, bloomFilter, geoService);
        Result result = shopService.queryById(12L);

        assertFalse(Boolean.TRUE.equals(result.getSuccess()));
    }
}
