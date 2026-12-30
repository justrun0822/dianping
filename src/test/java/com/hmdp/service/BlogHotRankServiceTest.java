package com.hmdp.service;

import com.hmdp.entity.Blog;
import com.hmdp.mapper.BlogMapper;
import com.hmdp.utils.DistributedLockManager;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BlogHotRankServiceTest {

    @Test
    @SuppressWarnings("unchecked")
    void refreshBlogScoreSetsRetentionTtlForDayWeekAndMonthKeys() {
        BlogMapper blogMapper = mock(BlogMapper.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ZSetOperations<String, String> zSet = mock(ZSetOperations.class);
        when(redis.opsForZSet()).thenReturn(zSet);

        Blog blog = new Blog()
                .setId(7L)
                .setLiked(10)
                .setComments(3)
                .setCreateTime(LocalDateTime.now());
        when(blogMapper.selectById(7L)).thenReturn(blog);

        BlogHotRankService service = new BlogHotRankService(
                blogMapper, redis, mock(DistributedLockManager.class));
        LocalDate today = LocalDate.now();

        service.refreshBlogScore(7L);

        String dayKey = service.rankKey(BlogHotRankService.ResultType.DAY, today);
        String weekKey = service.rankKey(BlogHotRankService.ResultType.WEEK, today);
        String monthKey = service.rankKey(BlogHotRankService.ResultType.MONTH, today);

        verify(zSet).add(eq(dayKey), eq("7"), anyDouble());
        verify(zSet).add(eq(weekKey), eq("7"), anyDouble());
        verify(zSet).add(eq(monthKey), eq("7"), anyDouble());
        verify(redis).expire(dayKey, 7L, TimeUnit.DAYS);
        verify(redis).expire(weekKey, 35L, TimeUnit.DAYS);
        verify(redis).expire(monthKey, 90L, TimeUnit.DAYS);
    }
}
