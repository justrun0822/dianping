package com.hmdp.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.hmdp.entity.Blog;
import com.hmdp.mapper.BlogMapper;
import com.hmdp.utils.DistributedLockManager;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.redisson.api.RLock;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static com.hmdp.utils.RedisConstants.BLOG_HOT_BASE_SCORE;
import static com.hmdp.utils.RedisConstants.BLOG_HOT_COMMENT_WEIGHT;
import static com.hmdp.utils.RedisConstants.BLOG_HOT_LIKE_WEIGHT;
import static com.hmdp.utils.RedisConstants.BLOG_HOT_RANK_REBUILD_LOCK;
import static com.hmdp.utils.RedisConstants.BLOG_HOT_RECENCY_WEIGHT;
import static com.hmdp.utils.RedisConstants.BLOG_HOT_RECENCY_WINDOW_DAYS;

@Service
@RequiredArgsConstructor
public class BlogHotRankService {

    private static final String DAY_PREFIX = "day";
    private static final String WEEK_PREFIX = "week";
    private static final String MONTH_PREFIX = "month";
    private static final long DAY_RANK_TTL_DAYS = 7L;
    private static final long WEEK_RANK_TTL_DAYS = 35L;
    private static final long MONTH_RANK_TTL_DAYS = 90L;

    private final BlogMapper blogMapper;
    private final StringRedisTemplate stringRedisTemplate;
    private final DistributedLockManager lockManager;

    public void refreshBlogScore(Long blogId) {
        Blog blog = loadBlog(blogId);
        if (blog == null) {
            return;
        }
        LocalDate today = LocalDate.now();
        if (blog.getStatus() != null && blog.getStatus() != 1) {
            String member = blog.getId().toString();
            stringRedisTemplate.opsForZSet().remove(rankKey(ResultType.DAY, today), member);
            stringRedisTemplate.opsForZSet().remove(rankKey(ResultType.WEEK, today), member);
            stringRedisTemplate.opsForZSet().remove(rankKey(ResultType.MONTH, today), member);
            return;
        }
        double score = calculateHotScore(blog);
        if (isToday(blog.getCreateTime())) {
            writeScore(rankKey(ResultType.DAY, today), blog.getId(), score, DAY_RANK_TTL_DAYS);
        }
        if (isThisWeek(blog.getCreateTime())) {
            writeScore(rankKey(ResultType.WEEK, today), blog.getId(), score, WEEK_RANK_TTL_DAYS);
        }
        if (isThisMonth(blog.getCreateTime())) {
            writeScore(rankKey(ResultType.MONTH, today), blog.getId(), score, MONTH_RANK_TTL_DAYS);
        }
    }

    public void rebuildAllRanks() {
        RLock lock = lockManager.getLock(BLOG_HOT_RANK_REBUILD_LOCK);
        if (!lock.tryLock()) {
            return;
        }
        try {
            writeSnapshotPaged();
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    public String rankKey(ResultType type, LocalDate date) {
        if (type == ResultType.DAY) {
            return buildRankKey(DAY_PREFIX, date);
        }
        if (type == ResultType.WEEK) {
            return buildRankKey(WEEK_PREFIX, startOfWeek(date));
        }
        return buildRankKey(MONTH_PREFIX, startOfMonth(date));
    }

    public String rankKey(String type, LocalDate date) {
        if (type == null || type.isBlank() || "day".equalsIgnoreCase(type)) {
            return rankKey(ResultType.DAY, date);
        }
        if ("week".equalsIgnoreCase(type)) {
            return rankKey(ResultType.WEEK, date);
        }
        if ("month".equalsIgnoreCase(type)) {
            return rankKey(ResultType.MONTH, date);
        }
        throw new IllegalArgumentException("不支持的排行榜类型: " + type);
    }

    public double calculateHotScore(Blog blog) {
        if (blog == null) {
            return 0D;
        }
        double likeScore = safeNumber(blog.getLiked()) * BLOG_HOT_LIKE_WEIGHT;
        double commentScore = safeNumber(blog.getComments()) * BLOG_HOT_COMMENT_WEIGHT;
        double recencyScore = calculateRecencyScore(blog.getCreateTime());
        return BLOG_HOT_BASE_SCORE + likeScore + commentScore + recencyScore;
    }

    private void writeSnapshotPaged() {
        LocalDate today = LocalDate.now();
        LocalDateTime startOfMonth = today.withDayOfMonth(1).atStartOfDay();
        String suffix = ":building:" + UUID.randomUUID();
        String stableDayKey = rankKey(ResultType.DAY, today);
        String stableWeekKey = rankKey(ResultType.WEEK, today);
        String stableMonthKey = rankKey(ResultType.MONTH, today);
        String temporaryDayKey = stableDayKey + suffix;
        String temporaryWeekKey = stableWeekKey + suffix;
        String temporaryMonthKey = stableMonthKey + suffix;
        byte[] dayKey = stringRedisTemplate.getStringSerializer().serialize(temporaryDayKey);
        byte[] weekKey = stringRedisTemplate.getStringSerializer().serialize(temporaryWeekKey);
        byte[] monthKey = stringRedisTemplate.getStringSerializer().serialize(temporaryMonthKey);
        boolean promoted = false;
        try {
            long lastId = 0L;
            final int batchSize = 1000;
            while (true) {
                List<Blog> blogs = blogMapper.selectList(new QueryWrapper<Blog>()
                        .select("id", "liked", "comments", "create_time", "status")
                        .and(w -> w.eq("status", 1).or().isNull("status"))
                        .ge("create_time", startOfMonth)
                        .gt("id", lastId)
                        .orderByAsc("id")
                        .last("limit " + batchSize));
                if (blogs == null || blogs.isEmpty()) {
                    break;
                }
                stringRedisTemplate.executePipelined((RedisCallback<Object>) connection -> {
                    for (Blog blog : blogs) {
                        double score = calculateHotScore(blog);
                        byte[] value = stringRedisTemplate.getStringSerializer()
                                .serialize(blog.getId().toString());
                        if (isToday(blog.getCreateTime())) {
                            connection.zSetCommands().zAdd(dayKey, score, value);
                        }
                        if (isThisWeek(blog.getCreateTime())) {
                            connection.zSetCommands().zAdd(weekKey, score, value);
                        }
                        if (isThisMonth(blog.getCreateTime())) {
                            connection.zSetCommands().zAdd(monthKey, score, value);
                        }
                    }
                    connection.keyCommands().expire(dayKey, 600);
                    connection.keyCommands().expire(weekKey, 600);
                    connection.keyCommands().expire(monthKey, 600);
                    return null;
                });
                lastId = blogs.get(blogs.size() - 1).getId();
                if (blogs.size() < batchSize) {
                    break;
                }
            }
            promote(temporaryDayKey, stableDayKey, DAY_RANK_TTL_DAYS);
            promote(temporaryWeekKey, stableWeekKey, WEEK_RANK_TTL_DAYS);
            promote(temporaryMonthKey, stableMonthKey, MONTH_RANK_TTL_DAYS);
            promoted = true;
        } finally {
            if (!promoted) {
                stringRedisTemplate.delete(List.of(temporaryDayKey, temporaryWeekKey, temporaryMonthKey));
            }
        }
    }

    private void writeScore(String key, Long blogId, double score, long ttlDays) {
        stringRedisTemplate.opsForZSet().add(key, blogId.toString(), score);
        stringRedisTemplate.expire(key, ttlDays, TimeUnit.DAYS);
    }

    private Blog loadBlog(Long blogId) {
        return blogId == null ? null : blogMapper.selectById(blogId);
    }

    public double currentDayScore(Long blogId) {
        Double score = stringRedisTemplate.opsForZSet().score(
                rankKey(ResultType.DAY, LocalDate.now()), blogId.toString());
        return score == null ? 0D : score;
    }

    private void promote(String temporaryKey, String stableKey, long ttlDays) {
        if (Boolean.TRUE.equals(stringRedisTemplate.hasKey(temporaryKey))) {
            stringRedisTemplate.rename(temporaryKey, stableKey);
            stringRedisTemplate.expire(stableKey, ttlDays, TimeUnit.DAYS);
        } else {
            stringRedisTemplate.delete(stableKey);
        }
    }

    private double calculateRecencyScore(LocalDateTime createTime) {
        if (createTime == null) {
            return 0D;
        }
        long ageDays = Math.max(0, ChronoUnit.DAYS.between(createTime, LocalDateTime.now()));
        if (ageDays >= BLOG_HOT_RECENCY_WINDOW_DAYS) {
            return 0D;
        }
        return (BLOG_HOT_RECENCY_WINDOW_DAYS - ageDays) * BLOG_HOT_RECENCY_WEIGHT;
    }

    private int safeNumber(Integer value) {
        return value == null ? 0 : value;
    }

    private String buildRankKey(String prefix, LocalDate date) {
        return "blog:hot:rank:" + prefix + ":" + date;
    }

    private LocalDate startOfWeek(LocalDate date) {
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    private LocalDate startOfMonth(LocalDate date) {
        return date.withDayOfMonth(1);
    }

    private boolean isThisWeek(LocalDateTime createTime) {
        if (createTime == null) {
            return false;
        }
        LocalDate today = LocalDate.now();
        LocalDate startOfWeek = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        return !createTime.toLocalDate().isBefore(startOfWeek) && !createTime.toLocalDate().isAfter(today);
    }

    private boolean isToday(LocalDateTime createTime) {
        return createTime != null && createTime.toLocalDate().equals(LocalDate.now());
    }

    private boolean isThisMonth(LocalDateTime createTime) {
        if (createTime == null) {
            return false;
        }
        LocalDate today = LocalDate.now();
        LocalDate startOfMonth = today.withDayOfMonth(1);
        return !createTime.toLocalDate().isBefore(startOfMonth) && !createTime.toLocalDate().isAfter(today);
    }

    public enum ResultType {
        DAY,
        WEEK,
        MONTH
    }
}
