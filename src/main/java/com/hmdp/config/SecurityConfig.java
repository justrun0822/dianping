package com.hmdp.config;

import com.hmdp.security.JwtAuthenticationFilter;
import com.hmdp.security.SecurityErrorWriter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtAuthenticationFilter jwtAuthenticationFilter,
            SecurityErrorWriter errorWriter) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, exception) ->
                                errorWriter.write(response, HttpStatus.UNAUTHORIZED,
                                        request.getAttribute(JwtAuthenticationFilter.AUTH_ERROR_CODE_ATTRIBUTE)
                                                instanceof String code ? code : "UNAUTHORIZED",
                                        request.getAttribute(JwtAuthenticationFilter.AUTH_ERROR_MESSAGE_ATTRIBUTE)
                                                instanceof String message ? message : "请先登录"))
                        .accessDeniedHandler((request, response, exception) ->
                                errorWriter.write(response, HttpStatus.FORBIDDEN,
                                        "FORBIDDEN", "没有访问权限")))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(HttpMethod.POST,
                                "/user/code", "/user/login", "/user/refresh", "/user/logout",
                                "/admin/login", "/admin/refresh", "/admin/logout").permitAll()
                        .requestMatchers(HttpMethod.GET, "/user/me", "/user/stats").authenticated()
                        .requestMatchers(HttpMethod.GET,
                                "/shop/**",
                                "/shop-type/**",
                                "/voucher/list/**",
                                "/blog/hot",
                                "/blog/hot/rank",
                                "/blog/{id:\\d+}",
                                "/blog/likes/**",
                                "/blog/of/user",
                                "/blog/of/shop/**",
                                "/blog-comments/blog/**",
                                "/user/{id:\\d+}",
                                "/user/info/**",
                                "/actuator/health/**",
                                "/v3/api-docs/**",
                                "/swagger-ui/**",
                                "/swagger-ui.html",
                                "/imgs/**",
                                "/uploads/**").permitAll()
                        .requestMatchers("/admin/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/shop", "/voucher", "/voucher/seckill")
                                .hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/shop").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/user/uv/count").hasRole("ADMIN")
                        .requestMatchers("/actuator/prometheus").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
