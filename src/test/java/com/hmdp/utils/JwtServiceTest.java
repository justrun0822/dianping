package com.hmdp.utils;

import com.hmdp.dto.UserDTO;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import java.time.Instant;
import java.util.Date;

/**
 * JwtService 的纯单元测试。
 *
 * <p>测试直接构造 JwtService，不启动 Spring 容器，也不依赖 MySQL、Redis 或 Docker，主要覆盖
 * token 正常往返、签名防篡改和 Authorization 请求头兼容性三个核心行为。
 */
class JwtServiceTest {

    /**
     * 仅用于测试的 Base64 HMAC 密钥，解码后长度大于 256 bit，满足 HS256 最低强度要求。
     * 该密钥不用于任何真实环境。
     */
    private static final String SECRET =
            "aG1kcC1qd3QtdGVzdC1zZWNyZXQtbXVzdC1iZS1hdC1sZWFzdC0zMi1ieXRlcw==";

    private JwtService jwtService;

    /** 每个测试使用一套新的 JwtService，避免不同测试之间共享可变状态。 */
    @BeforeEach
    void setUp() {
        jwtService = new JwtService(SECRET, "hmdp-test", 30);
    }

    /** 验证登录用户写入 JWT 后，能够经过验签并完整恢复为 UserDTO。 */
    @Test
    void createAndParseTokenRestoresUser() {
        // given：准备签发 token 所需的最小用户信息。
        UserDTO expected = new UserDTO();
        expected.setId(101L);
        expected.setNickName("user_test");
        expected.setIcon("/imgs/test.png");

        // when：签发并立即解析 token，再模拟拦截器将 Claims 转回当前用户。
        Claims claims = jwtService.parseToken(jwtService.createToken(expected));
        UserDTO actual = jwtService.toUserDTO(claims);

        // then：业务 Claims、签发方、唯一 jti 和过期时间都应存在且正确。
        assertEquals(expected.getId(), actual.getId());
        assertEquals(expected.getNickName(), actual.getNickName());
        assertEquals(expected.getIcon(), actual.getIcon());
        assertEquals("hmdp-test", claims.getIssuer());
        assertNotNull(claims.getId());
        assertNotNull(claims.getExpiration());
    }

    /** 验证 JWT 任意内容被篡改后无法通过 HS256 签名校验。 */
    @Test
    void parseTokenRejectsTamperedSignature() {
        UserDTO user = new UserDTO();
        user.setId(101L);
        String token = jwtService.createToken(user);

        // 修改 compact JWT 的最后一个字符，模拟客户端伪造或传输过程中内容被改动。
        String tampered = token.substring(0, token.length() - 1)
                + (token.endsWith("a") ? "b" : "a");

        // 签名不再匹配时必须抛出 JwtException，不能返回未经验证的 Claims。
        assertThrows(JwtException.class, () -> jwtService.parseToken(tampered));
    }

    /** 验证标准 Bearer 格式、大小写变体以及迁移前裸 token 格式都能被正确解析。 */
    @Test
    void resolveTokenSupportsBearerAndLegacyRawToken() {
        assertEquals("abc.def.ghi", jwtService.resolveToken("Bearer abc.def.ghi"));
        assertEquals("abc.def.ghi", jwtService.resolveToken("bearer  abc.def.ghi"));
        assertEquals("abc.def.ghi", jwtService.resolveToken("abc.def.ghi"));
    }

    @Test
    void parseTokenRejectsExpiredAccessToken() {
        String expired = Jwts.builder()
                .issuer("hmdp-test")
                .subject("101")
                .id("expired-test")
                .issuedAt(Date.from(Instant.now().minusSeconds(120)))
                .expiration(Date.from(Instant.now().minusSeconds(60)))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(SECRET)), Jwts.SIG.HS256)
                .compact();

        assertThrows(ExpiredJwtException.class, () -> jwtService.parseToken(expired));
    }
}
