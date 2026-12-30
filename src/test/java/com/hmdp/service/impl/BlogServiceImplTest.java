package com.hmdp.service.impl;

import com.baomidou.mybatisplus.extension.conditions.query.QueryChainWrapper;
import com.hmdp.dto.Result;
import com.hmdp.dto.ScrollResult;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.Blog;
import com.hmdp.entity.User;
import com.hmdp.service.BlogHotRankService;
import com.hmdp.service.IFollowService;
import com.hmdp.service.IUserService;
import com.hmdp.utils.UserHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.DefaultTypedTuple;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BlogServiceImplTest {

    @AfterEach
    void clearUser() {
        UserHolder.removeUser();
    }

    @Test
    @SuppressWarnings("unchecked")
    void queryBlogHotRankPreservesRedisZSetDescendingOrder() {
        IUserService userService = mock(IUserService.class);
        IFollowService followService = mock(IFollowService.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ZSetOperations<String, String> zSet = mock(ZSetOperations.class);
        BlogHotRankService hotRankService = mock(BlogHotRankService.class);
        when(redis.opsForZSet()).thenReturn(zSet);

        Set<ZSetOperations.TypedTuple<String>> tuples = new LinkedHashSet<>();
        tuples.add(new DefaultTypedTuple<>("999", 500.0));
        tuples.add(new DefaultTypedTuple<>("2", 400.0));
        tuples.add(new DefaultTypedTuple<>("100", 300.0));
        tuples.add(new DefaultTypedTuple<>("1", 200.0));
        when(zSet.reverseRangeWithScores("blog:hot:rank:day:2026-12-30", 0, 9))
                .thenReturn(tuples);

        Blog b999 = new Blog().setId(999L).setUserId(10L);
        Blog b2 = new Blog().setId(2L).setUserId(10L);
        Blog b100 = new Blog().setId(100L).setUserId(10L);
        Blog b1 = new Blog().setId(1L).setUserId(10L);

        User author = new User();
        author.setId(10L);
        author.setNickName("tester");
        when(userService.listByIds(anyCollection())).thenReturn(List.of(author));

        QueryChainWrapper<Blog> queryChain = mock(QueryChainWrapper.class);
        when(queryChain.in(eq("id"), anyCollection())).thenReturn(queryChain);
        when(queryChain.last(anyString())).thenReturn(queryChain);
        when(queryChain.list()).thenReturn(List.of(b999, b2, b100, b1));

        BlogServiceImpl service = spy(new BlogServiceImpl(
                userService, followService, redis, hotRankService, Runnable::run));
        doReturn(queryChain).when(service).query();

        Result result = service.queryBlogHotRank("blog:hot:rank:day:2026-12-30", 1);

        assertTrue(Boolean.TRUE.equals(result.getSuccess()));
        verify(queryChain).last("order by field(id,999,2,100,1)");
        List<Blog> returned = (List<Blog>) result.getData();
        assertEquals(List.of(999L, 2L, 100L, 1L), returned.stream().map(Blog::getId).toList());
        assertEquals(500.0, returned.get(0).getHotScore());
        assertEquals(200.0, returned.get(3).getHotScore());
    }

    @Test
    @SuppressWarnings("unchecked")
    void queryBlogOfFollowReturnsEmptyScrollResultWhenFeedIsEmpty() {
        UserDTO user = new UserDTO();
        user.setId(99L);
        UserHolder.saveUser(user);

        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ZSetOperations<String, String> zSet = mock(ZSetOperations.class);
        when(redis.opsForZSet()).thenReturn(zSet);
        when(zSet.reverseRangeByScoreWithScores(eq("feed:99"), anyDouble(), anyDouble(), anyLong(), anyLong()))
                .thenReturn(Collections.emptySet());

        BlogServiceImpl service = new BlogServiceImpl(
                mock(IUserService.class), mock(IFollowService.class),
                redis, mock(BlogHotRankService.class), Runnable::run);

        Result result = service.queryBlogOfFollow(1700000000000L, -5);

        assertTrue(Boolean.TRUE.equals(result.getSuccess()));
        ScrollResult scroll = (ScrollResult) result.getData();
        assertNotNull(scroll);
        assertTrue(scroll.getList().isEmpty());
        assertEquals(0, scroll.getOffset());
        assertEquals(1700000000000L, scroll.getMinTime());
    }
}
