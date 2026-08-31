package com.hmdp.service;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** Writes and clears the browser-only refresh-token cookie. */
@Component
public class RefreshTokenCookieService {

    public static final String COOKIE_NAME = "hmdp_refresh";

    private final boolean secure;
    private final String path;

    public RefreshTokenCookieService(
            @Value("${hmdp.jwt.refresh-cookie-secure:false}") boolean secure,
            @Value("${hmdp.jwt.refresh-cookie-path:/api/user}") String path) {
        this.secure = secure;
        this.path = path;
    }

    public void write(HttpServletResponse response, String token, long maxAgeSeconds) {
        add(response, token, Duration.ofSeconds(maxAgeSeconds));
    }

    public void clear(HttpServletResponse response) {
        add(response, "", Duration.ZERO);
    }

    private void add(HttpServletResponse response, String value, Duration maxAge) {
        ResponseCookie cookie = ResponseCookie.from(COOKIE_NAME, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Strict")
                .path(path)
                .maxAge(maxAge)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
