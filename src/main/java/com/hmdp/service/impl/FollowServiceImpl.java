package com.hmdp.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.dto.Result;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.Follow;
import com.hmdp.entity.User;
import com.hmdp.mapper.FollowMapper;
import com.hmdp.service.FollowRedisIndexService;
import com.hmdp.service.IFollowService;
import com.hmdp.service.IUserService;
import com.hmdp.utils.RedisConstants;
import com.hmdp.utils.UserHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.Set;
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
public class FollowServiceImpl extends ServiceImpl<FollowMapper, Follow> implements IFollowService {
    private final StringRedisTemplate stringRedisTemplate;
    private final IUserService userService;
    private final FollowRedisIndexService followRedisIndexService;

    @Override
    @Transactional
    public Result follow(Long followUserId, Boolean isFollow) {
        Long userId = UserHolder.getUser().getId();
        if (followUserId == null) {
            return Result.fail("目标用户 ID 不能为空");
        }
        if (Boolean.TRUE.equals(isFollow)) {
            if (userId.equals(followUserId)) {
                return Result.fail("不能关注自己");
            }
            Long existing = query()
                    .eq("user_id", userId)
                    .eq("follow_user_id", followUserId)
                    .count();
            if (existing != null && existing > 0L) {
                afterCommit(() -> followRedisIndexService.add(userId, followUserId));
                return Result.ok();
            }
            Follow follow = new Follow();
            follow.setFollowUserId(followUserId);
            follow.setUserId(userId);
            try {
                boolean isSuccess = save(follow);
                if (isSuccess) {
                    afterCommit(() -> followRedisIndexService.add(userId, followUserId));
                }
            } catch (DuplicateKeyException e) {
                // Concurrent duplicate follow is treated idempotently.
                afterCommit(() -> followRedisIndexService.add(userId, followUserId));
            }
        } else {
            boolean isSuccess = remove(new QueryWrapper<Follow>()
                    .eq("user_id", userId)
                    .eq("follow_user_id", followUserId));
            if (isSuccess) {
                afterCommit(() -> followRedisIndexService.remove(userId, followUserId));
            }
        }
        return Result.ok();
    }

    @Override
    public Result isFollow(Long followUserId) {
        Long userId = UserHolder.getUser().getId();
        Long count = query().eq("user_id", userId).eq("follow_user_id", followUserId).count();
        return Result.ok(count != null && count > 0);
    }

    @Override
    public Result followCommons(Long id) {
        Long userId = UserHolder.getUser().getId();
        String key = RedisConstants.FOLLOWS_KEY + userId;
        String key2 = RedisConstants.FOLLOWS_KEY + id;
        Set<String> intersect = stringRedisTemplate.opsForSet().intersect(key, key2);
        if (intersect == null || intersect.isEmpty()) {
            return Result.ok(Collections.emptyList());
        }
        List<Long> ids = intersect.stream().map(Long::valueOf).collect(Collectors.toList());
        List<UserDTO> userDTOS = userService
                .listByIds(ids).stream()
                .map(user -> BeanUtil.copyProperties(user, UserDTO.class))
                .collect(Collectors.toList());
        return Result.ok(userDTOS);
    }

    @Override
    public Result listMyFollows() {
        Long userId = UserHolder.getUser().getId();
        List<Follow> follows = query()
                .eq("user_id", userId)
                .orderByDesc("create_time", "id")
                .last("limit 200")
                .list();
        if (follows == null || follows.isEmpty()) {
            return Result.ok(Collections.emptyList());
        }
        List<Long> targetIds = follows.stream()
                .map(Follow::getFollowUserId)
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        if (targetIds.isEmpty()) {
            return Result.ok(Collections.emptyList());
        }
        Map<Long, User> usersById = userService.listByIds(targetIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        List<UserDTO> result = targetIds.stream()
                .map(usersById::get)
                .filter(Objects::nonNull)
                .map(user -> BeanUtil.copyProperties(user, UserDTO.class))
                .collect(Collectors.toList());
        return Result.ok(result);
    }

    private void afterCommit(Runnable updateProjection) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            try {
                updateProjection.run();
            } catch (RuntimeException e) {
                log.error("Failed to update follow Redis projection; startup rebuild can repair it", e);
            }
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    updateProjection.run();
                } catch (RuntimeException e) {
                    log.error("Failed to update follow Redis projection; startup rebuild can repair it", e);
                }
            }
        });
    }
}
