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
import java.util.Date;
import java.util.UUID;

/**
 * Issues, rotates, and revokes refresh JWTs backed by one-time Redis session keys,
 * with strict principal scope isolation between C-end users and admin accounts.
 */
@Service
public class RefreshTokenService {

    public static final String SCOPE_USER = "USER";
    public static final String SCOPE_ADMIN = "ADMIN";

    private static final String TOKEN_TYPE_CLAIM = "tokenType";
    private static final String TOKEN_TYPE = "refresh";
    private static final String SESSION_ID_CLAIM = "sid";
    private static final String SCOPE_CLAIM = "scope";
    private static final String ISSUED_AT_MS_CLAIM = "iatMs";
    private static final DefaultRedisScript<Long> ROTATE_SCRIPT;

    static {
        ROTATE_SCRIPT = new DefaultRedisScript<>();
        ROTATE_SCRIPT.setLocation(new ClassPathResource("rotateRefreshToken.lua"));
        ROTATE_SCRIPT.setResultType(Long.class);
    }

    private final StringRedisTemplate redisTemplate;
    private final SecretKey signingKey;
    private final String issuer;
    private final Duration lifetime;
    private final JwtParser parser;

    public RefreshTokenService(
            StringRedisTemplate redisTemplate,
            @Value("${hmdp.jwt.refresh-secret}") String base64Secret,
            @Value("${hmdp.jwt.refresh-issuer:hmdp-refresh}") String issuer,
            @Value("${hmdp.jwt.refresh-expiration-days:7}") long expirationDays) {
        if (expirationDays <= 0) {
            throw new IllegalArgumentException("Refresh token expiration must be positive");
        }
        this.redisTemplate = redisTemplate;
        this.signingKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(base64Secret));
        this.issuer = issuer;
        this.lifetime = Duration.ofDays(expirationDays);
        this.parser = Jwts.parser().verifyWith(signingKey).requireIssuer(issuer).build();
    }

    public IssuedRefreshToken issue(Long userId) {
        return issue(userId, SCOPE_USER);
    }

    public IssuedRefreshToken issue(Long userId, String scope) {
        return issue(userId, normalizeScope(scope), UUID.randomUUID().toString());
    }

    public IssuedRefreshToken rotate(String refreshToken) {
        return rotate(refreshToken, SCOPE_USER);
    }

    public IssuedRefreshToken rotate(String refreshToken, String expectedScope) {
        String normalizedExpectedScope = normalizeScope(expectedScope);
        Claims claims = parse(refreshToken);
        String tokenType = claims.get(TOKEN_TYPE_CLAIM, String.class);
        String sessionId = claims.get(SESSION_ID_CLAIM, String.class);
        String scope = claims.get(SCOPE_CLAIM, String.class);
        if (!TOKEN_TYPE.equals(tokenType)
                || sessionId == null || sessionId.isBlank()
                || !normalizedExpectedScope.equals(scope)) {
            throw invalid("REFRESH_TOKEN_INVALID", "刷新令牌类型或作用域无效");
        }

        Long userId;
        try {
            userId = Long.valueOf(claims.getSubject());
        } catch (RuntimeException e) {
            throw invalid("REFRESH_TOKEN_INVALID", "刷新令牌用户无效");
        }

        if (isRevokedForPrincipal(normalizedExpectedScope, userId, resolveIssuedAtMs(claims))) {
            redisTemplate.delete(key(claims.getId()));
            throw invalid("REFRESH_TOKEN_REVOKED", "登录会话已失效，请重新登录");
        }

        IssuedRefreshToken next = create(userId, normalizedExpectedScope, sessionId);
        String expectedValue = sessionValue(normalizedExpectedScope, userId, sessionId);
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
        revoke(refreshToken, SCOPE_USER);
    }

    public void revoke(String refreshToken, String expectedScope) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return;
        }
        try {
            String normalizedExpectedScope = normalizeScope(expectedScope);
            Claims claims = parse(refreshToken);
            String scope = claims.get(SCOPE_CLAIM, String.class);
            if (!normalizedExpectedScope.equals(scope)) {
                return;
            }
            redisTemplate.delete(key(claims.getId()));
        } catch (RefreshTokenException ignored) {
            // An invalid or expired refresh token has no usable server-side session.
        }
    }

    public void revokeAllForPrincipal(String scope, Long userId) {
        if (userId == null) {
            return;
        }
        String normalizedScope = normalizeScope(scope);
        redisTemplate.opsForValue().set(
                revokedBeforeKey(normalizedScope, userId),
                String.valueOf(System.currentTimeMillis()),
                lifetime);
    }

    public long maxAgeSeconds() {
        return lifetime.toSeconds();
    }

    private IssuedRefreshToken issue(Long userId, String scope, String sessionId) {
        IssuedRefreshToken issued = create(userId, scope, sessionId);
        redisTemplate.opsForValue().set(
                key(issued.jwtId()),
                sessionValue(scope, userId, sessionId),
                lifetime);
        return issued;
    }

    private IssuedRefreshToken create(Long userId, String scope, String sessionId) {
        long nowMs = System.currentTimeMillis();
        Date issuedAt = new Date(nowMs);
        Date expiration = new Date(nowMs + lifetime.toMillis());
        String jwtId = UUID.randomUUID().toString();
        String token = Jwts.builder()
                .issuer(issuer)
                .subject(String.valueOf(userId))
                .id(jwtId)
                .issuedAt(issuedAt)
                .expiration(expiration)
                .claim(TOKEN_TYPE_CLAIM, TOKEN_TYPE)
                .claim(SESSION_ID_CLAIM, sessionId)
                .claim(SCOPE_CLAIM, scope)
                .claim(ISSUED_AT_MS_CLAIM, nowMs)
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

    private boolean isRevokedForPrincipal(String scope, Long userId, long issuedAtMs) {
        String raw = redisTemplate.opsForValue().get(revokedBeforeKey(scope, userId));
        if (raw == null || raw.isBlank()) {
            return false;
        }
        try {
            long revokedBefore = Long.parseLong(raw);
            return issuedAtMs < revokedBefore;
        } catch (NumberFormatException ignored) {
            return false;
        }
    }

    private long resolveIssuedAtMs(Claims claims) {
        Object custom = claims.get(ISSUED_AT_MS_CLAIM);
        if (custom instanceof Number number) {
            return number.longValue();
        }
        Date issuedAt = claims.getIssuedAt();
        return issuedAt == null ? 0L : issuedAt.getTime();
    }

    private String normalizeScope(String scope) {
        if (SCOPE_ADMIN.equalsIgnoreCase(scope)) {
            return SCOPE_ADMIN;
        }
        return SCOPE_USER;
    }

    private String key(String jwtId) {
        return RedisConstants.REFRESH_TOKEN_KEY + jwtId;
    }

    private String revokedBeforeKey(String scope, Long userId) {
        return RedisConstants.REFRESH_TOKEN_REVOKED_BEFORE_KEY + scope + ":" + userId;
    }

    private String sessionValue(String scope, Long userId, String sessionId) {
        return scope + ":" + userId + ":" + sessionId;
    }

    private RefreshTokenException invalid(String code, String message) {
        return new RefreshTokenException(code, message);
    }

    public record IssuedRefreshToken(Long userId, String sessionId, String jwtId, String token) {
    }
}
