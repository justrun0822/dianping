package com.hmdp.security;

import com.hmdp.dto.UserDTO;
import com.hmdp.service.JwtBlacklistService;
import com.hmdp.utils.JwtService;
import com.hmdp.utils.UserHolder;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    public static final String AUTH_ERROR_CODE_ATTRIBUTE = "hmdp.auth.errorCode";
    public static final String AUTH_ERROR_MESSAGE_ATTRIBUTE = "hmdp.auth.errorMessage";

    private final JwtService jwtService;
    private final JwtBlacklistService jwtBlacklistService;

    public JwtAuthenticationFilter(JwtService jwtService, JwtBlacklistService jwtBlacklistService) {
        this.jwtService = jwtService;
        this.jwtBlacklistService = jwtBlacklistService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        try {
            String token = jwtService.resolveToken(request.getHeader("Authorization"));
            if (token != null) {
                authenticate(token, request);
            }
            filterChain.doFilter(request, response);
        } finally {
            UserHolder.removeUser();
            SecurityContextHolder.clearContext();
            MDC.remove("userId");
        }
    }

    private void authenticate(String token, HttpServletRequest request) {
        try {
            Claims claims = jwtService.parseToken(token);
            if (jwtBlacklistService.isBlacklisted(claims.getId())) {
                setAuthError(request, "ACCESS_TOKEN_REVOKED", "登录凭证已注销");
                return;
            }
            UserDTO user = jwtService.toUserDTO(claims);
            String role = user.getRole() == null ? "USER" : user.getRole();
            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(
                            user,
                            null,
                            Collections.singletonList(new SimpleGrantedAuthority("ROLE_" + role)));
            SecurityContextHolder.getContext().setAuthentication(authentication);
            UserHolder.saveUser(user);
            MDC.put("userId", String.valueOf(user.getId()));
        } catch (ExpiredJwtException e) {
            setAuthError(request, "ACCESS_TOKEN_EXPIRED", "登录凭证已过期");
        } catch (JwtException | IllegalArgumentException e) {
            setAuthError(request, "ACCESS_TOKEN_INVALID", "登录凭证无效");
        }
    }

    private void setAuthError(HttpServletRequest request, String code, String message) {
        request.setAttribute(AUTH_ERROR_CODE_ATTRIBUTE, code);
        request.setAttribute(AUTH_ERROR_MESSAGE_ATTRIBUTE, message);
    }
}
