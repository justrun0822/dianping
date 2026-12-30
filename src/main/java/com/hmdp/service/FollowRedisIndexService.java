package com.hmdp.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.hmdp.entity.Follow;
import com.hmdp.mapper.FollowMapper;
import com.hmdp.utils.DistributedLockManager;
import com.hmdp.utils.RedisConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** Rebuildable Redis Set projection for common-follow queries. */
@Slf4j
@Service
@Order(4)
@RequiredArgsConstructor
public class FollowRedisIndexService implements ApplicationRunner {

    private static final String REBUILD_LOCK = "lock:index:follows:rebuild";
    private final FollowMapper followMapper;
    private final StringRedisTemplate redisTemplate;
    private final DistributedLockManager lockManager;

    @Override
    public void run(ApplicationArguments args) {
        try {
            rebuild();
        } catch (RuntimeException e) {
            log.warn("Follow Set rebuild skipped", e);
        }
    }

    public void rebuild() {
        RLock lock = lockManager.getLock(REBUILD_LOCK);
        if (!lock.tryLock()) {
            return;
        }
        String runId = UUID.randomUUID().toString();
        Map<Long, String> temporaryKeys = new HashMap<>();
        Set<Long> userIds = new HashSet<>();
        try {
            long lastId = 0L;
            final int batchSize = 1000;
            while (true) {
                List<Follow> batch = followMapper.selectList(new QueryWrapper<Follow>()
                        .select("id", "user_id", "follow_user_id")
                        .gt("id", lastId)
                        .orderByAsc("id")
                        .last("limit " + batchSize));
                if (batch.isEmpty()) {
                    break;
                }
                for (Follow follow : batch) {
                    userIds.add(follow.getUserId());
                    String temporaryKey = temporaryKeys.computeIfAbsent(
                            follow.getUserId(),
                            ignored -> RedisConstants.FOLLOWS_KEY + follow.getUserId()
                                    + ":building:" + runId);
                    redisTemplate.opsForSet().add(
                            temporaryKey, follow.getFollowUserId().toString());
                    redisTemplate.expire(temporaryKey, 10, TimeUnit.MINUTES);
                }
                lastId = batch.get(batch.size() - 1).getId();
                if (batch.size() < batchSize) {
                    break;
                }
            }

            Set<String> previousUsers = redisTemplate.opsForSet()
                    .members(RedisConstants.FOLLOW_INDEX_USERS_KEY);
            for (Map.Entry<Long, String> entry : temporaryKeys.entrySet()) {
                redisTemplate.persist(entry.getValue());
                redisTemplate.rename(
                        entry.getValue(), RedisConstants.FOLLOWS_KEY + entry.getKey());
            }
            temporaryKeys.clear();
            if (previousUsers != null) {
                for (String previousUser : previousUsers) {
                    if (!userIds.contains(Long.valueOf(previousUser))) {
                        redisTemplate.delete(RedisConstants.FOLLOWS_KEY + previousUser);
                    }
                }
            }
            redisTemplate.delete(RedisConstants.FOLLOW_INDEX_USERS_KEY);
            if (!userIds.isEmpty()) {
                redisTemplate.opsForSet().add(
                        RedisConstants.FOLLOW_INDEX_USERS_KEY,
                        userIds.stream().map(String::valueOf).toArray(String[]::new));
            }
            log.info("Rebuilt follow Set projection, users={}", userIds.size());
        } finally {
            if (!temporaryKeys.isEmpty()) {
                redisTemplate.delete(temporaryKeys.values());
            }
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    public void add(Long userId, Long followedUserId) {
        redisTemplate.opsForSet().add(
                RedisConstants.FOLLOWS_KEY + userId, followedUserId.toString());
        redisTemplate.opsForSet().add(
                RedisConstants.FOLLOW_INDEX_USERS_KEY, userId.toString());
    }

    public void remove(Long userId, Long followedUserId) {
        redisTemplate.opsForSet().remove(
                RedisConstants.FOLLOWS_KEY + userId, followedUserId.toString());
    }
}
