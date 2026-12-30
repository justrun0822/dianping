package com.hmdp.service;

import com.hmdp.exception.RefreshTokenException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RefreshTokenServiceTest {

    private static final String SECRET =
            "cmVmcmVzaC10b2tlbi10ZXN0LXNlY3JldC1tdXN0LWJlLWxvbmdlci10aGFuLTMyLWJ5dGVz";
    private StringRedisTemplate redis;
    private ValueOperations<String, String> values;
    private RefreshTokenService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redis = mock(StringRedisTemplate.class);
        values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        service = new RefreshTokenService(redis, SECRET, "refresh-test", 7);
    }

    @Test
    void issueStoresOnlyServerSideSessionAndRotateReplacesJti() {
        RefreshTokenService.IssuedRefreshToken first = service.issue(42L);
        when(redis.execute(
                any(DefaultRedisScript.class), anyList(), anyString(), anyString()))
                .thenReturn(1L);

        RefreshTokenService.IssuedRefreshToken second = service.rotate(first.token());

        assertEquals(42L, second.userId());
        assertEquals(first.sessionId(), second.sessionId());
        assertNotEquals(first.jwtId(), second.jwtId());
        assertNotEquals(first.token(), second.token());
        verify(values).set(anyString(), anyString(), any(Duration.class));
        verify(redis).execute(
                any(DefaultRedisScript.class), anyList(), anyString(), anyString());
    }

    @Test
    void usedRefreshTokenCannotBeReplayed() {
        RefreshTokenService.IssuedRefreshToken first = service.issue(42L);
        when(redis.execute(
                any(DefaultRedisScript.class), anyList(), anyString(), anyString()))
                .thenReturn(0L);

        RefreshTokenException error = assertThrows(
                RefreshTokenException.class, () -> service.rotate(first.token()));
        assertEquals("REFRESH_TOKEN_REPLAYED", error.getErrorCode());
    }

    @Test
    void tamperedRefreshTokenIsRejected() {
        String token = service.issue(42L).token();
        String tampered = token.substring(0, token.length() - 1)
                + (token.endsWith("a") ? "b" : "a");

        RefreshTokenException error = assertThrows(
                RefreshTokenException.class, () -> service.rotate(tampered));
        assertEquals("REFRESH_TOKEN_INVALID", error.getErrorCode());
    }

    @Test
    void independentDevicesReceiveIndependentRevocableSessions() {
        RefreshTokenService.IssuedRefreshToken first = service.issue(42L);
        RefreshTokenService.IssuedRefreshToken second = service.issue(42L);

        assertNotEquals(first.sessionId(), second.sessionId());
        assertNotEquals(first.jwtId(), second.jwtId());

        service.revoke(first.token());
        verify(redis).delete(eq("login:refresh:" + first.jwtId()));
    }

    @Test
    void crossDomainRefreshTokenIsRejectedAcrossUserAndAdminScopes() {
        RefreshTokenService.IssuedRefreshToken userRefresh =
                service.issue(1L, RefreshTokenService.SCOPE_USER);

        RefreshTokenException adminReject = assertThrows(
                RefreshTokenException.class,
                () -> service.rotate(userRefresh.token(), RefreshTokenService.SCOPE_ADMIN));
        assertEquals("REFRESH_TOKEN_INVALID", adminReject.getErrorCode());

        RefreshTokenService.IssuedRefreshToken adminRefresh =
                service.issue(1L, RefreshTokenService.SCOPE_ADMIN);
        RefreshTokenException userReject = assertThrows(
                RefreshTokenException.class,
                () -> service.rotate(adminRefresh.token(), RefreshTokenService.SCOPE_USER));
        assertEquals("REFRESH_TOKEN_INVALID", userReject.getErrorCode());
    }

    @Test
    void revokedBeforeTimestampRejectsPreviouslyIssuedRefreshTokens() {
        RefreshTokenService.IssuedRefreshToken issued =
                service.issue(7L, RefreshTokenService.SCOPE_ADMIN);
        when(values.get("login:refresh:revoked-before:ADMIN:7"))
                .thenReturn(String.valueOf(System.currentTimeMillis() + 10_000L));

        RefreshTokenException error = assertThrows(
                RefreshTokenException.class,
                () -> service.rotate(issued.token(), RefreshTokenService.SCOPE_ADMIN));
        assertEquals("REFRESH_TOKEN_REVOKED", error.getErrorCode());
    }

    @Test
    void cookieIsHttpOnlyStrictAndCanBeCleared() {
        RefreshTokenCookieService cookies = new RefreshTokenCookieService(true, "/api/user");
        MockHttpServletResponse response = new MockHttpServletResponse();
        cookies.write(response, "refresh.jwt", 60L);
        String issued = response.getHeader("Set-Cookie");
        assertTrue(issued.contains("HttpOnly"));
        assertTrue(issued.contains("Secure"));
        assertTrue(issued.contains("SameSite=Strict"));
        assertTrue(issued.contains("Path=/api/user"));

        MockHttpServletResponse clearedResponse = new MockHttpServletResponse();
        cookies.clear(clearedResponse);
        assertTrue(clearedResponse.getHeader("Set-Cookie").contains("Max-Age=0"));
    }

    @Test
    void prodConfigDefaultsRefreshCookieSecureToTrueAndAllowsEnvOverride() throws Exception {
        YamlPropertySourceLoader loader = new YamlPropertySourceLoader();
        List<PropertySource<?>> sources = loader.load(
                "application-prod", new ClassPathResource("application-prod.yaml"));

        MockEnvironment defaultEnv = new MockEnvironment();
        sources.forEach(source -> defaultEnv.getPropertySources().addLast(source));
        assertEquals(Boolean.TRUE,
                defaultEnv.getProperty("hmdp.jwt.refresh-cookie-secure", Boolean.class));

        MockEnvironment perfEnv = new MockEnvironment()
                .withProperty("JWT_REFRESH_COOKIE_SECURE", "false");
        sources.forEach(source -> perfEnv.getPropertySources().addLast(source));
        assertEquals(Boolean.FALSE,
                perfEnv.getProperty("hmdp.jwt.refresh-cookie-secure", Boolean.class));
    }
}
