package com.hmdp.service.impl;

import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.dto.BlogCommentDTO;
import com.hmdp.dto.BlogCommentRequest;
import com.hmdp.dto.Result;
import com.hmdp.entity.Blog;
import com.hmdp.entity.BlogComments;
import com.hmdp.entity.User;
import com.hmdp.mapper.BlogCommentsMapper;
import com.hmdp.mapper.BlogMapper;
import com.hmdp.service.BlogHotRankService;
import com.hmdp.service.IBlogCommentsService;
import com.hmdp.service.IUserService;
import com.hmdp.utils.SystemConstants;
import com.hmdp.utils.UserHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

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
    private final IUserService userService;

    @Override
    @Transactional
    public Result saveComment(BlogCommentRequest request) {
        Blog blog = blogMapper.selectById(request.getBlogId());
        if (blog == null || (blog.getStatus() != null && blog.getStatus() != 1)) {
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

        Runnable refreshRank = () -> {
            try {
                blogHotRankService.refreshBlogScore(request.getBlogId());
            } catch (RuntimeException e) {
                // The scheduled full rebuild is the recovery path for a transient Redis error.
                log.error("Failed to refresh hot rank after comment commit, blogId={}",
                        request.getBlogId(), e);
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    refreshRank.run();
                }
            });
        } else {
            refreshRank.run();
        }
        return Result.ok(comment.getId());
    }

    @Override
    public Result queryByBlogId(Long blogId, Integer current) {
        int pageNum = current == null || current < 1 ? 1 : current;
        Page<BlogComments> page = query()
                .eq("blog_id", blogId)
                .and(wrapper -> wrapper.eq("status", false).or().isNull("status"))
                .orderByDesc("create_time", "id")
                .page(new Page<>(pageNum, SystemConstants.MAX_PAGE_SIZE));
        List<BlogComments> records = page.getRecords();
        if (records == null || records.isEmpty()) {
            return Result.ok(Collections.emptyList(), 0L);
        }

        Set<Long> userIds = records.stream()
                .map(BlogComments::getUserId)
                .collect(Collectors.toSet());
        Map<Long, User> usersById = userService.listByIds(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        List<BlogCommentDTO> dtos = records.stream().map(comment -> {
            User author = usersById.get(comment.getUserId());
            return new BlogCommentDTO()
                    .setId(comment.getId())
                    .setUserId(comment.getUserId())
                    .setNickName(author != null ? author.getNickName() : "探店用户")
                    .setIcon(author != null ? author.getIcon() : null)
                    .setBlogId(comment.getBlogId())
                    .setParentId(comment.getParentId())
                    .setAnswerId(comment.getAnswerId())
                    .setContent(comment.getContent())
                    .setLiked(comment.getLiked() == null ? 0 : comment.getLiked())
                    .setCreateTime(comment.getCreateTime());
        }).collect(Collectors.toList());
        return Result.ok(dtos, page.getTotal());
    }
}
