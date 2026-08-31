package com.hmdp.service;

import com.hmdp.exception.RefreshTokenException;
import com.hmdp.utils.RedisConstants;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Duration;
import java.util.Collections;
import java.util.Date;
import java.util.UUID;

/**
 * Issues signed refresh JWTs while keeping their revocable session state in Redis.
 * Only the JWT id and non-sensitive user/session identifiers are stored server-side.
 */
@Service
public class RefreshTokenService {

    private static final String TOKEN_TYPE = "refresh";
    private static final String TOKEN_TYPE_CLAIM = "tokenType";
    private static final String SESSION_ID_CLAIM = "sessionId";
    private static final DefaultRedisScript<Long> ROTATE_SCRIPT;

    static {
        ROTATE_SCRIPT = new DefaultRedisScript<>();
        ROTATE_SCRIPT.setLocation(new ClassPathResource("rotateRefreshToken.lua"));
        ROTATE_SCRIPT.setResultType(Long.class);
    }

    private final StringRedisTemplate redisTemplate;
    private final SecretKey signingKey;
    private final JwtParser parser;
    private final String issuer;
    private final Duration lifetime;

    public RefreshTokenService(
            StringRedisTemplate redisTemplate,
            @Value("${hmdp.jwt.refresh-secret}") String base64Secret,
            @Value("${hmdp.jwt.refresh-issuer:hmdp-refresh}") String issuer,
            @Value("${hmdp.jwt.refresh-expiration-days:7}") long expirationDays) {
        if (expirationDays <= 0) {
            throw new IllegalArgumentException("Refresh JWT expiration must be greater than zero");
        }
        this.redisTemplate = redisTemplate;
        this.signingKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(base64Secret));
        this.issuer = issuer;
        this.lifetime = Duration.ofDays(expirationDays);
        this.parser = Jwts.parser().verifyWith(signingKey).requireIssuer(issuer).build();
    }

    public IssuedRefreshToken issue(Long userId) {
        return issue(userId, UUID.randomUUID().toString());
    }

    public IssuedRefreshToken rotate(String refreshToken) {
        Claims claims = parse(refreshToken);
        String tokenType = claims.get(TOKEN_TYPE_CLAIM, String.class);
        String sessionId = claims.get(SESSION_ID_CLAIM, String.class);
        if (!TOKEN_TYPE.equals(tokenType) || sessionId == null || sessionId.isBlank()) {
            throw invalid("REFRESH_TOKEN_INVALID", "刷新令牌类型无效");
        }

        Long userId;
        try {
            userId = Long.valueOf(claims.getSubject());
        } catch (RuntimeException e) {
            throw invalid("REFRESH_TOKEN_INVALID", "刷新令牌用户无效");
        }

        IssuedRefreshToken next = create(userId, sessionId);
        String expectedValue = sessionValue(userId, sessionId);
        Long rotated = redisTemplate.execute(
                ROTATE_SCRIPT,
                java.util.List.of(key(claims.getId()), key(next.jwtId())),
                expectedValue,
                String.valueOf(lifetime.toMillis()));
        if (rotated == null || rotated != 1L) {
            throw invalid("REFRESH_TOKEN_REPLAYED", "刷新令牌已失效或已被使用");
        }
        return next;
    }

    public void revoke(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return;
        }
        try {
            Claims claims = parse(refreshToken);
            redisTemplate.delete(key(claims.getId()));
        } catch (RefreshTokenException ignored) {
            // An invalid or expired refresh token has no usable server-side session.
        }
    }

    public long maxAgeSeconds() {
        return lifetime.toSeconds();
    }

    private IssuedRefreshToken issue(Long userId, String sessionId) {
        IssuedRefreshToken issued = create(userId, sessionId);
        redisTemplate.opsForValue().set(
                key(issued.jwtId()),
                sessionValue(userId, sessionId),
                lifetime);
        return issued;
    }

    private IssuedRefreshToken create(Long userId, String sessionId) {
        Date issuedAt = new Date();
        Date expiration = new Date(issuedAt.getTime() + lifetime.toMillis());
        String jwtId = UUID.randomUUID().toString();
        String token = Jwts.builder()
                .issuer(issuer)
                .subject(String.valueOf(userId))
                .id(jwtId)
                .issuedAt(issuedAt)
                .expiration(expiration)
                .claim(TOKEN_TYPE_CLAIM, TOKEN_TYPE)
                .claim(SESSION_ID_CLAIM, sessionId)
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();
        return new IssuedRefreshToken(userId, sessionId, jwtId, token);
    }

    private Claims parse(String token) {
        if (token == null || token.isBlank()) {
            throw invalid("REFRESH_TOKEN_MISSING", "缺少刷新令牌");
        }
        try {
            return parser.parseSignedClaims(token).getPayload();
        } catch (JwtException | IllegalArgumentException e) {
            throw invalid("REFRESH_TOKEN_INVALID", "刷新令牌无效或已过期");
        }
    }

    private String key(String jwtId) {
        return RedisConstants.REFRESH_TOKEN_KEY + jwtId;
    }

    private String sessionValue(Long userId, String sessionId) {
        return userId + ":" + sessionId;
    }

    private RefreshTokenException invalid(String code, String message) {
        return new RefreshTokenException(code, message);
    }

    public record IssuedRefreshToken(Long userId, String sessionId, String jwtId, String token) {
    }
}
