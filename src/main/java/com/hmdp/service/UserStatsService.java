package com.hmdp.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.hmdp.dto.Result;
import com.hmdp.dto.UserStatsDTO;
import com.hmdp.entity.Blog;
import com.hmdp.entity.Follow;
import com.hmdp.mapper.BlogMapper;
import com.hmdp.mapper.FollowMapper;
import com.hmdp.utils.UserHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class UserStatsService {

    private final FollowMapper followMapper;
    private final BlogMapper blogMapper;
    private final IUserService userService;

    public UserStatsDTO currentUserStats() {
        Long userId = UserHolder.getUser().getId();
        long followingCount = safeCount(followMapper.selectCount(
                new QueryWrapper<Follow>().eq("user_id", userId)));
        long fansCount = safeCount(followMapper.selectCount(
                new QueryWrapper<Follow>().eq("follow_user_id", userId)));

        List<Blog> userBlogs = blogMapper.selectList(
                new QueryWrapper<Blog>().select("liked").eq("user_id", userId));
        long likedTotal = userBlogs == null ? 0L : userBlogs.stream()
                .mapToLong(blog -> blog.getLiked() == null ? 0L : blog.getLiked())
                .sum();

        int monthSignCount = 0;
        Result monthDays = userService.signMonthDays();
        if (monthDays != null && monthDays.getData() instanceof List<?> days) {
            monthSignCount = days.size();
        }
        return new UserStatsDTO(
                followingCount,
                fansCount,
                likedTotal,
                monthSignCount,
                monthSignCount * 5);
    }

    private long safeCount(Long value) {
        return value == null ? 0L : value;
    }
}
