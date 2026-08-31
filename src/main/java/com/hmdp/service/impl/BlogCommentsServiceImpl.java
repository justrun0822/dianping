package com.hmdp.service.impl;

import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.hmdp.dto.BlogCommentRequest;
import com.hmdp.dto.Result;
import com.hmdp.entity.Blog;
import com.hmdp.entity.BlogComments;
import com.hmdp.mapper.BlogMapper;
import com.hmdp.mapper.BlogCommentsMapper;
import com.hmdp.service.BlogHotRankService;
import com.hmdp.service.IBlogCommentsService;
import com.hmdp.utils.UserHolder;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * <p>
 *  服务实现类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class BlogCommentsServiceImpl extends ServiceImpl<BlogCommentsMapper, BlogComments>
        implements IBlogCommentsService {

    private final BlogMapper blogMapper;
    private final BlogHotRankService blogHotRankService;

    @Override
    @Transactional
    public Result saveComment(BlogCommentRequest request) {
        Blog blog = blogMapper.selectById(request.getBlogId());
        if (blog == null) {
            return Result.notFound("博客不存在");
        }

        BlogComments comment = new BlogComments()
                .setUserId(UserHolder.getUser().getId())
                .setBlogId(request.getBlogId())
                .setParentId(request.getParentId() == null ? 0L : request.getParentId())
                .setAnswerId(request.getAnswerId() == null ? 0L : request.getAnswerId())
                .setContent(request.getContent().trim())
                .setLiked(0)
                .setStatus(false);
        if (!save(comment)) {
            throw new IllegalStateException("评论保存失败");
        }
        int changed = blogMapper.update(
                null,
                new UpdateWrapper<Blog>()
                        .setSql("comments = COALESCE(comments, 0) + 1")
                        .eq("id", request.getBlogId()));
        if (changed != 1) {
            throw new IllegalStateException("博客评论数更新失败");
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    blogHotRankService.refreshBlogScore(request.getBlogId());
                } catch (RuntimeException e) {
                    // The scheduled full rebuild is the recovery path for a transient Redis error.
                    log.error("Failed to refresh hot rank after comment commit, blogId={}",
                            request.getBlogId(), e);
                }
            }
        });
        return Result.ok(comment.getId());
    }

}
