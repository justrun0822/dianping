package com.hmdp.service;

import cn.hutool.core.util.StrUtil;
import com.hmdp.utils.RedisConstants;
import io.jsonwebtoken.Claims;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.concurrent.TimeUnit;

/**
 * 使用 Redis 实现 JWT 主动注销黑名单。
 *
 * <p>JWT 验签本身是无状态的：只要签名正确且没有到达 exp，服务端通常无法主动让它失效。
 * 为保留原项目“退出后立即失效”的行为，注销时把 token 的唯一编号 jti 写入 Redis。
 * 后续请求即使通过签名校验，只要 jti 在黑名单中，也不会恢复登录用户。
 *
 * <p>Redis 只保存 jti，不保存完整 JWT 和用户信息，可以减少敏感数据暴露与存储开销。
 */
@Service
public class JwtBlacklistService {

    /** 用于读写注销记录的 Redis 字符串操作模板。 */
    private final StringRedisTemplate stringRedisTemplate;

    /**
     * @param stringRedisTemplate Spring 管理的 Redis 客户端
     */
    public JwtBlacklistService(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
    }

    /**
     * 判断指定 JWT 是否已经被主动注销。
     *
     * @param jwtId JWT 的标准 jti Claim
     * @return jti 非空并且对应 Redis 黑名单 Key 存在时返回 true
     */
    public boolean isBlacklisted(String jwtId) {
        // Boolean.TRUE.equals 同时兼容 Redis 返回 false 和极少数情况下返回 null。
        return StrUtil.isNotBlank(jwtId)
                && Boolean.TRUE.equals(stringRedisTemplate.hasKey(RedisConstants.JWT_BLACKLIST_KEY + jwtId));
    }

    /**
     * 撤销一个已经通过验签的 JWT。
     *
     * <p>黑名单 TTL 只设置为 JWT 的剩余寿命。token 到达 exp 后，验签器本身就会拒绝它，
     * 对应黑名单记录也会自动删除，不会永久占用 Redis。
     *
     * @param claims 待撤销 JWT 中已经验证过的 Claims
     */
    public void revoke(Claims claims) {
        String jwtId = claims.getId();
        Date expiration = claims.getExpiration();

        // 本项目签发的 token 一定包含 jti 和 exp；防御性判断可避免异常 token 生成无效 Key。
        if (StrUtil.isBlank(jwtId) || expiration == null) {
            return;
        }

        long remainingMillis = expiration.getTime() - System.currentTimeMillis();

        // 已经过期的 token 无须加入黑名单，因为 JwtParser 已经会按 exp 拒绝它。
        if (remainingMillis > 0) {
            stringRedisTemplate.opsForValue().set(
                    RedisConstants.JWT_BLACKLIST_KEY + jwtId,
                    // Value 本身没有业务含义，鉴权时只检查 Key 是否存在。
                    "1",
                    remainingMillis,
                    TimeUnit.MILLISECONDS
            );
        }
    }
}
