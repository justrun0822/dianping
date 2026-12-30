package com.hmdp.service.impl;

import com.baomidou.mybatisplus.extension.conditions.query.QueryChainWrapper;
import com.hmdp.dto.Result;
import com.hmdp.entity.ShopType;
import com.hmdp.utils.RedisConstants;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.ListOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ShopTypeServiceImplTest {

    @Test
    @SuppressWarnings("unchecked")
    void coldMissWritesTemporaryListWithTtlAndRenamesAtomically() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ListOperations<String, String> lists = mock(ListOperations.class);
        when(redis.opsForList()).thenReturn(lists);
        when(lists.range(RedisConstants.SHOP_TYPE_KEY, 0, -1)).thenReturn(Collections.emptyList());

        ShopType food = new ShopType().setId(1L).setName("美食").setSort(1).setStatus(1);
        ShopType ktv = new ShopType().setId(2L).setName("KTV").setSort(2).setStatus(1);
        QueryChainWrapper<ShopType> queryChain = mock(QueryChainWrapper.class);
        when(queryChain.and(any())).thenReturn(queryChain);
        when(queryChain.orderByAsc("sort")).thenReturn(queryChain);
        when(queryChain.list()).thenReturn(List.of(food, ktv));

        ShopTypeServiceImpl service = spy(new ShopTypeServiceImpl(redis));
        doReturn(queryChain).when(service).query();

        Result result = service.querySort();

        assertTrue(Boolean.TRUE.equals(result.getSuccess()));
        assertEquals(2, ((List<?>) result.getData()).size());

        ArgumentCaptor<String> tempKeyCaptor = ArgumentCaptor.forClass(String.class);
        verify(lists).rightPushAll(tempKeyCaptor.capture(), anyCollection());
        String tempKey = tempKeyCaptor.getValue();
        assertTrue(tempKey.startsWith(RedisConstants.SHOP_TYPE_KEY + "building:"));
        verify(redis).expire(eq(tempKey), anyLong(), eq(TimeUnit.SECONDS));
        verify(redis).rename(tempKey, RedisConstants.SHOP_TYPE_KEY);
        verify(lists, never()).rightPush(eq(RedisConstants.SHOP_TYPE_KEY), anyString());
    }
}
