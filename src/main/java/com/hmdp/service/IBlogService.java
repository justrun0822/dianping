package com.hmdp.service;

import com.hmdp.dto.Result;
import com.hmdp.entity.Blog;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * <p>
 *  服务类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
public interface IBlogService extends IService<Blog> {

    Result queryBlogById(Long id);

    Result queryHotBlog(Integer current);

    Result queryBlogHotRank(Integer current);

    Result queryBlogHotRank(String rankKey, Integer current);

    Result updateLike(Long id);

    Result queryBlogLikes(Long id);

    Result saveBlog(Blog blog);

    Result queryBlogOfShop(Long shopId, Integer current);

    Result queryBlogOfFollow(Long max, Integer offset);

    @Deprecated
    default Result quertBlogOfFollow(Long max, Integer offset) {
        return queryBlogOfFollow(max, offset);
    }
}
