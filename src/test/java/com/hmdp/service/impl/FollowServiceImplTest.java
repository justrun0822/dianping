package com.hmdp.service.impl;

import com.baomidou.mybatisplus.extension.conditions.query.QueryChainWrapper;
import com.hmdp.dto.Result;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.Follow;
import com.hmdp.entity.User;
import com.hmdp.service.FollowRedisIndexService;
import com.hmdp.service.IUserService;
import com.hmdp.utils.UserHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FollowServiceImplTest {

    private StringRedisTemplate redis;
    private IUserService userService;
    private FollowRedisIndexService followIndexService;
    private FollowServiceImpl service;

    @BeforeEach
    void setUp() {
        redis = mock(StringRedisTemplate.class);
        userService = mock(IUserService.class);
        followIndexService = mock(FollowRedisIndexService.class);
        service = spy(new FollowServiceImpl(redis, userService, followIndexService));
        UserDTO current = new UserDTO();
        current.setId(10L);
        UserHolder.saveUser(current);
    }

    @AfterEach
    void tearDown() {
        UserHolder.removeUser();
    }

    @Test
    void cannotFollowSelf() {
        Result result = service.follow(10L, true);
        assertFalse(Boolean.TRUE.equals(result.getSuccess()));
        assertEquals("不能关注自己", result.getErrorMsg());
    }

    @Test
    @SuppressWarnings("unchecked")
    void duplicateFollowIsHandledIdempotentlyWithoutServerError() {
        QueryChainWrapper<Follow> queryChain = mock(QueryChainWrapper.class);
        when(queryChain.eq(anyString(), any())).thenReturn(queryChain);
        when(queryChain.count()).thenReturn(0L);
        doReturn(queryChain).when(service).query();
        doThrow(new DuplicateKeyException("duplicate")).when(service).save(any(Follow.class));

        Result result = service.follow(20L, true);

        assertTrue(Boolean.TRUE.equals(result.getSuccess()));
        verify(followIndexService).add(10L, 20L);
    }

    @Test
    @SuppressWarnings("unchecked")
    void listMyFollowsReturnsFollowedUsersInOrder() {
        QueryChainWrapper<Follow> queryChain = mock(QueryChainWrapper.class);
        when(queryChain.eq("user_id", 10L)).thenReturn(queryChain);
        when(queryChain.orderByDesc("create_time", "id")).thenReturn(queryChain);
        when(queryChain.last("limit 200")).thenReturn(queryChain);
        Follow f1 = new Follow();
        f1.setUserId(10L);
        f1.setFollowUserId(2L);
        Follow f2 = new Follow();
        f2.setUserId(10L);
        f2.setFollowUserId(1L);
        when(queryChain.list()).thenReturn(List.of(f1, f2));
        doReturn(queryChain).when(service).query();

        User u1 = new User();
        u1.setId(1L);
        u1.setNickName("用户1");
        User u2 = new User();
        u2.setId(2L);
        u2.setNickName("用户2");
        when(userService.listByIds(anyCollection())).thenReturn(List.of(u1, u2));

        Result result = service.listMyFollows();

        assertTrue(Boolean.TRUE.equals(result.getSuccess()));
        List<UserDTO> users = (List<UserDTO>) result.getData();
        assertEquals(List.of(2L, 1L), users.stream().map(UserDTO::getId).toList());
    }
}
