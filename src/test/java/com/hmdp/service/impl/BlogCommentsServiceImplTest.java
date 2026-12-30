package com.hmdp.service.impl;

import com.baomidou.mybatisplus.extension.conditions.query.QueryChainWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hmdp.dto.BlogCommentDTO;
import com.hmdp.dto.Result;
import com.hmdp.entity.BlogComments;
import com.hmdp.entity.User;
import com.hmdp.mapper.BlogMapper;
import com.hmdp.service.BlogHotRankService;
import com.hmdp.service.IUserService;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

class BlogCommentsServiceImplTest {

    @Test
    @SuppressWarnings("unchecked")
    void queryByBlogIdReturnsPagedCommentsWithAuthors() {
        BlogMapper blogMapper = mock(BlogMapper.class);
        BlogHotRankService hotRankService = mock(BlogHotRankService.class);
        IUserService userService = mock(IUserService.class);

        BlogComments comment = new BlogComments()
                .setId(101L)
                .setBlogId(5L)
                .setUserId(8L)
                .setParentId(0L)
                .setAnswerId(0L)
                .setContent("味道不错")
                .setLiked(2)
                .setCreateTime(LocalDateTime.of(2026, 12, 30, 12, 0));

        Page<BlogComments> page = new Page<>(1, 10);
        page.setRecords(List.of(comment));
        page.setTotal(1L);

        QueryChainWrapper<BlogComments> queryChain = mock(QueryChainWrapper.class);
        when(queryChain.eq("blog_id", 5L)).thenReturn(queryChain);
        when(queryChain.and(any())).thenReturn(queryChain);
        when(queryChain.orderByDesc("create_time", "id")).thenReturn(queryChain);
        when(queryChain.page(any(Page.class))).thenReturn(page);

        User author = new User();
        author.setId(8L);
        author.setNickName("美食家");
        author.setIcon("/imgs/icons/icon1.jpg");
        when(userService.listByIds(anyCollection())).thenReturn(List.of(author));

        BlogCommentsServiceImpl service = spy(
                new BlogCommentsServiceImpl(blogMapper, hotRankService, userService));
        doReturn(queryChain).when(service).query();

        Result result = service.queryByBlogId(5L, 1);

        assertTrue(Boolean.TRUE.equals(result.getSuccess()));
        assertEquals(1L, result.getTotal());
        List<BlogCommentDTO> dtos = (List<BlogCommentDTO>) result.getData();
        assertEquals(1, dtos.size());
        assertEquals("美食家", dtos.get(0).getNickName());
        assertEquals("味道不错", dtos.get(0).getContent());
    }
}
