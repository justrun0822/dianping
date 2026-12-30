package com.hmdp.service.impl;

import com.hmdp.dto.Result;
import com.hmdp.dto.UserDTO;
import com.hmdp.service.VerificationCodeRateLimiter;
import com.hmdp.utils.JwtService;
import com.hmdp.utils.UserHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.BitFieldSubCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserServiceImplTest {

    @AfterEach
    void clearUser() {
        UserHolder.removeUser();
    }

    @Test
    @SuppressWarnings("unchecked")
    void consecutiveSignCountContinuesAcrossMonthBoundary() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(values.bitField(any(String.class), any(BitFieldSubCommands.class)))
                .thenReturn(List.of(1L), List.of(3L));
        UserServiceImpl service = new UserServiceImpl(
                redis, mock(JwtService.class), mock(VerificationCodeRateLimiter.class));
        UserDTO user = new UserDTO();
        user.setId(42L);
        UserHolder.saveUser(user);

        Result result = service.signCount(LocalDate.of(2026, 9, 1));

        assertEquals(3, result.getData());
        verify(values).bitField(eq("sign:42:202609"), any(BitFieldSubCommands.class));
        verify(values).bitField(eq("sign:42:202608"), any(BitFieldSubCommands.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void signMonthDaysDecodesSignedDayNumbersFromMonthBitmap() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        // September has 30 days: bits for day 1 (MSB), day 2, and day 30 (LSB)
        long bits = (1L << 29) | (1L << 28) | 1L;
        when(values.bitField(eq("sign:42:202609"), any(BitFieldSubCommands.class)))
                .thenReturn(List.of(bits));

        UserServiceImpl service = new UserServiceImpl(
                redis, mock(JwtService.class), mock(VerificationCodeRateLimiter.class));
        UserDTO user = new UserDTO();
        user.setId(42L);
        UserHolder.saveUser(user);

        Result result = service.signMonthDays(LocalDate.of(2026, 9, 15));

        assertEquals(List.of(1, 2, 30), result.getData());
    }
}
