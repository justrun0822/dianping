package com.hmdp.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.BooleanUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.dto.Result;
import com.hmdp.dto.ScrollResult;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.Blog;
import com.hmdp.entity.Follow;
import com.hmdp.entity.User;
import com.hmdp.mapper.BlogMapper;
import com.hmdp.service.BlogHotRankService;
import com.hmdp.service.IBlogService;
import com.hmdp.service.IFollowService;
import com.hmdp.service.IUserService;
import com.hmdp.utils.SystemConstants;
import com.hmdp.utils.UserHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.hmdp.utils.RedisConstants.BLOG_LIKED_KEY;
import static com.hmdp.utils.RedisConstants.FEED_KEY;

@Service
@RequiredArgsConstructor
public class BlogServiceImpl extends ServiceImpl<BlogMapper, Blog> implements IBlogService {
    private static final long FEED_MAX_ITEMS = 500L;
    private static final long FEED_TTL_SECONDS = 30L * 24 * 3600;

    private final IUserService userService;
    private final IFollowService followService;
    private final StringRedisTemplate stringRedisTemplate;
    private final BlogHotRankService blogHotRankService;

    @Qualifier("feedFanoutExecutor")
    private final Executor feedFanoutExecutor;

    @Override
    public Result queryHotBlog(Integer current) {
        Page<Blog> page = query()
                .and(w -> w.eq("status", 1).or().isNull("status"))
                .orderByDesc("liked")
                .page(new Page<>(current, SystemConstants.MAX_PAGE_SIZE));
        List<Blog> records = page.getRecords();
        fillBlogUsers(records);
        records.forEach(blog -> {
            isBlogLiked(blog);
            blog.setHotScore(currentHotScore(blog));
        });
        return Result.ok(records);
    }

    @Override
    public Result queryBlogHotRank(Integer current) {
        return queryBlogHotRank(
                blogHotRankService.rankKey(BlogHotRankService.ResultType.DAY, LocalDate.now()),
                current);
    }

    @Override
    public Result queryBlogHotRank(String rankKey, Integer current) {
        long from = (long) (current - 1) * SystemConstants.MAX_PAGE_SIZE;
        long end = (long) current * SystemConstants.MAX_PAGE_SIZE - 1;
        Set<ZSetOperations.TypedTuple<String>> tuples = stringRedisTemplate.opsForZSet()
                .reverseRangeWithScores(rankKey, from, end);
        if (tuples == null || tuples.isEmpty()) {
            return Result.ok(Collections.emptyList());
        }

        Map<Long, Double> scoreMap = new LinkedHashMap<>();
        for (ZSetOperations.TypedTuple<String> tuple : tuples) {
            if (tuple.getValue() == null || tuple.getValue().isBlank()) {
                continue;
            }
            scoreMap.putIfAbsent(
                    Long.valueOf(tuple.getValue()),
                    tuple.getScore() == null ? 0D : tuple.getScore());
        }

        List<Long> ids = new ArrayList<>(scoreMap.keySet());
        if (ids.isEmpty()) {
            return Result.ok(Collections.emptyList());
        }

        String idStr = StrUtil.join(",", ids);
        List<Blog> blogs = query()
                .in("id", ids)
                .last("order by field(id," + idStr + ")")
                .list()
                .stream()
                .filter(blog -> blog.getStatus() == null || blog.getStatus() == 1)
                .collect(Collectors.toList());
        fillBlogUsers(blogs);
        blogs.forEach(blog -> {
            isBlogLiked(blog);
            blog.setHotScore(scoreMap.getOrDefault(blog.getId(), 0D));
        });
        return Result.ok(blogs);
    }

    @Override
    public Result updateLike(Long id) {
        Long userId = UserHolder.getUser().getId();
        String key = BLOG_LIKED_KEY + id;
        Double score = stringRedisTemplate.opsForZSet().score(key, userId.toString());
        if (score == null) {
            boolean isSuccess = update().setSql("liked=liked+1").eq("id", id).update();
            if (isSuccess) {
                try {
                    Boolean added = stringRedisTemplate.opsForZSet()
                            .add(key, userId.toString(), System.currentTimeMillis());
                    if (!BooleanUtil.isTrue(added)) {
                        update().setSql("liked=liked-1").eq("id", id).gt("liked", 0).update();
                    } else {
                        refreshBlogHotScore(id);
                    }
                } catch (RuntimeException e) {
                    update().setSql("liked=liked-1").eq("id", id).gt("liked", 0).update();
                    throw e;
                }
            }
        } else {
            boolean isSuccess = update()
                    .setSql("liked=liked-1")
                    .eq("id", id)
                    .gt("liked", 0)
                    .update();
            if (isSuccess) {
                try {
                    Long removed = stringRedisTemplate.opsForZSet().remove(key, userId.toString());
                    if (removed == null || removed == 0L) {
                        update().setSql("liked=liked+1").eq("id", id).update();
                    } else {
                        refreshBlogHotScore(id);
                    }
                } catch (RuntimeException e) {
                    update().setSql("liked=liked+1").eq("id", id).update();
                    throw e;
                }
            }
        }
        return Result.ok();
    }

    @Override
    public Result queryBlogLikes(Long id) {
        String key = BLOG_LIKED_KEY + id;
        Set<String> top5 = stringRedisTemplate.opsForZSet().range(key, 0, 4);
        if (top5 == null || top5.isEmpty()) {
            return Result.ok(Collections.emptyList());
        }
        List<Long> ids = top5.stream().map(Long::valueOf).collect(Collectors.toList());
        String idStr = StrUtil.join(",", ids);
        List<UserDTO> userDTOS = userService.query()
                .in("id", ids).last("order by field(id," + idStr + ")").list()
                .stream()
                .map(user -> BeanUtil.copyProperties(user, UserDTO.class))
                .collect(Collectors.toList());
        return Result.ok(userDTOS);
    }

    @Override
    public Result queryBlogOfShop(Long shopId, Integer current) {
        int safePage = current == null || current < 1 ? 1 : current;
        Page<Blog> page = query()
                .eq("shop_id", shopId)
                .and(w -> w.eq("status", 1).or().isNull("status"))
                .orderByDesc("liked", "create_time")
                .page(new Page<>(safePage, SystemConstants.MAX_PAGE_SIZE));
        List<Blog> records = page.getRecords();
        fillBlogUsers(records);
        records.forEach(this::isBlogLiked);
        return Result.ok(records);
    }

    @Override
    public Result saveBlog(Blog blog) {
        UserDTO user = UserHolder.getUser();
        blog.setUserId(user.getId());
        if (blog.getStatus() == null) {
            blog.setStatus(1);
        }
        boolean isSuccess = save(blog);
        if (!isSuccess) {
            return Result.fail("新增笔记失败");
        }
        long publishedAt = System.currentTimeMillis();
        refreshBlogHotScore(blog.getId());
        feedFanoutExecutor.execute(() -> fanOutBlog(blog.getId(), user.getId(), publishedAt));
        return Result.ok(blog.getId());
    }

    @Override
    public Result queryBlogOfFollow(Long max, Integer offset) {
        Long userId = UserHolder.getUser().getId();
        long safeMax = max == null || max < 0 ? System.currentTimeMillis() : max;
        int safeOffset = offset == null || offset < 0 ? 0 : offset;
        String key = FEED_KEY + userId;
        Set<ZSetOperations.TypedTuple<String>> typedTuples = stringRedisTemplate.opsForZSet()
                .reverseRangeByScoreWithScores(key, 0, safeMax, safeOffset, 2);
        if (typedTuples == null || typedTuples.isEmpty()) {
            ScrollResult empty = new ScrollResult();
            empty.setList(Collections.emptyList());
            empty.setMinTime(safeMax);
            empty.setOffset(0);
            return Result.ok(empty);
        }
        List<Long> ids = new ArrayList<>(typedTuples.size());
        long minTime = 0;
        int os = 1;
        for (ZSetOperations.TypedTuple<String> typedTuple : typedTuples) {
            ids.add(Long.valueOf(typedTuple.getValue()));
            long time = typedTuple.getScore().longValue();
            if (time == minTime) {
                os++;
            } else {
                minTime = time;
                os = 1;
            }
        }

        String idStr = StrUtil.join(",", ids);
        List<Blog> blogs = query()
                .in("id", ids)
                .and(w -> w.eq("status", 1).or().isNull("status"))
                .last("order by field(id," + idStr + ")").list();

        fillBlogUsers(blogs);
        blogs.forEach(this::isBlogLiked);

        // When minTime equals the input cursor, accumulate safeOffset to prevent infinite pagination loops.
        int nextOffset = (minTime == safeMax) ? safeOffset + os : os;
        ScrollResult scrollResult = new ScrollResult();
        scrollResult.setList(blogs);
        scrollResult.setOffset(nextOffset);
        scrollResult.setMinTime(minTime);
        return Result.ok(scrollResult);
    }

    @Override
    public Result queryBlogById(Long id) {
        Blog blog = getById(id);
        if (blog == null) {
            return Result.notFound("博客不存在");
        }
        if (blog.getStatus() != null && blog.getStatus() != 1) {
            UserDTO current = UserHolder.getUser();
            boolean visibleToCurrent = current != null && (
                    current.getId().equals(blog.getUserId()) || "ADMIN".equals(current.getRole()));
            if (!visibleToCurrent) {
                return Result.notFound("博客不存在");
            }
        }
        queryBlogUser(blog);
        isBlogLiked(blog);
        return Result.ok(blog);
    }

    private void isBlogLiked(Blog blog) {
        UserDTO user = UserHolder.getUser();
        if (user == null) {
            return;
        }
        Long userId = user.getId();
        String key = BLOG_LIKED_KEY + blog.getId();
        Double score = stringRedisTemplate.opsForZSet().score(key, userId.toString());
        blog.setIsLike(score != null);
    }

    private void queryBlogUser(Blog blog) {
        Long userId = blog.getUserId();
        User user = userService.getById(userId);
        if (user == null) {
            return;
        }
        blog.setName(user.getNickName());
        blog.setIcon(user.getIcon());
    }

    private void fillBlogUsers(List<Blog> blogs) {
        if (blogs == null || blogs.isEmpty()) {
            return;
        }
        Set<Long> userIds = blogs.stream()
                .map(Blog::getUserId)
                .collect(Collectors.toSet());
        Map<Long, User> usersById = userService.listByIds(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        blogs.forEach(blog -> {
            User user = usersById.get(blog.getUserId());
            if (user != null) {
                blog.setName(user.getNickName());
                blog.setIcon(user.getIcon());
            }
        });
    }

    private void fanOutBlog(Long blogId, Long authorId, long publishedAt) {
        final int batchSize = 500;
        long lastId = 0L;
        while (true) {
            List<Follow> batch = followService.query()
                    .eq("follow_user_id", authorId)
                    .gt("id", lastId)
                    .orderByAsc("id")
                    .last("limit " + batchSize)
                    .list();
            if (batch.isEmpty()) {
                return;
            }
            byte[] value = stringRedisTemplate.getStringSerializer().serialize(blogId.toString());
            stringRedisTemplate.executePipelined((RedisCallback<Object>) connection -> {
                for (Follow follow : batch) {
                    byte[] key = stringRedisTemplate.getStringSerializer()
                            .serialize(FEED_KEY + follow.getUserId());
                    connection.zSetCommands().zAdd(key, publishedAt, value);
                    connection.zSetCommands().zRemRange(key, 0, -(FEED_MAX_ITEMS + 1));
                    connection.keyCommands().expire(key, FEED_TTL_SECONDS);
                }
                return null;
            });
            lastId = batch.get(batch.size() - 1).getId();
            if (batch.size() < batchSize) {
                return;
            }
        }
    }

    private double currentHotScore(Blog blog) {
        if (blog == null) {
            return 0D;
        }
        double redisScore = blogHotRankService.currentDayScore(blog.getId());
        if (redisScore > 0D) {
            return redisScore;
        }
        return blog.getHotScore() == null ? 0D : blog.getHotScore();
    }

    private void refreshBlogHotScore(Long blogId) {
        Blog blog = getById(blogId);
        if (blog == null) {
            return;
        }
        blogHotRankService.refreshBlogScore(blogId);
    }
}
