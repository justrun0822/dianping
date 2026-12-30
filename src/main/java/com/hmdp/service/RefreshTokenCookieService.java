package com.hmdp.service;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** Writes and clears the browser-only refresh-token cookies for C-end and Admin portals. */
@Component
public class RefreshTokenCookieService {

    public static final String COOKIE_NAME = "hmdp_refresh";
    public static final String ADMIN_COOKIE_NAME = "hmdp_admin_refresh";

    private final boolean secure;
    private final String path;
    private final String adminPath;

    public RefreshTokenCookieService(
            @Value("${hmdp.jwt.refresh-cookie-secure:false}") boolean secure,
            @Value("${hmdp.jwt.refresh-cookie-path:/api/user}") String path) {
        this(secure, path, "/api/admin");
    }

    @org.springframework.beans.factory.annotation.Autowired
    public RefreshTokenCookieService(
            @Value("${hmdp.jwt.refresh-cookie-secure:false}") boolean secure,
            @Value("${hmdp.jwt.refresh-cookie-path:/api/user}") String path,
            @Value("${hmdp.jwt.admin-refresh-cookie-path:/api/admin}") String adminPath) {
        this.secure = secure;
        this.path = path;
        this.adminPath = adminPath;
    }

    public void write(HttpServletResponse response, String token, long maxAgeSeconds) {
        add(response, COOKIE_NAME, path, token, Duration.ofSeconds(maxAgeSeconds));
    }

    public void clear(HttpServletResponse response) {
        add(response, COOKIE_NAME, path, "", Duration.ZERO);
    }

    public void writeAdmin(HttpServletResponse response, String token, long maxAgeSeconds) {
        add(response, ADMIN_COOKIE_NAME, adminPath, token, Duration.ofSeconds(maxAgeSeconds));
    }

    public void clearAdmin(HttpServletResponse response) {
        add(response, ADMIN_COOKIE_NAME, adminPath, "", Duration.ZERO);
    }

    private void add(HttpServletResponse response, String cookieName, String cookiePath,
                     String value, Duration maxAge) {
        ResponseCookie cookie = ResponseCookie.from(cookieName, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Strict")
                .path(cookiePath)
                .maxAge(maxAge)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
