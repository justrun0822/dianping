package com.hmdp.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.RandomUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.dto.LoginFormDTO;
import com.hmdp.dto.Result;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.User;
import com.hmdp.mapper.UserMapper;
import com.hmdp.service.IUserService;
import com.hmdp.service.VerificationCodeRateLimiter;
import com.hmdp.utils.JwtService;
import com.hmdp.utils.RedisConstants;
import com.hmdp.utils.RegexUtils;
import com.hmdp.utils.SystemConstants;
import com.hmdp.utils.UserHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.connection.BitFieldSubCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static com.hmdp.utils.RedisConstants.SECURITY_BOOTSTRAP_ADMIN_LOCK;
import static com.hmdp.utils.RedisConstants.USER_SIGN_KEY;

@Service
@Slf4j
@RequiredArgsConstructor
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements IUserService {
    private final StringRedisTemplate stringRedisTemplate;
    private final JwtService jwtService;
    private final VerificationCodeRateLimiter verificationCodeRateLimiter;

    @Value("${hmdp.security.bootstrap-admin-phone:}")
    private String bootstrapAdminPhone;

    @Value("${hmdp.auth.log-verification-code:false}")
    private boolean logVerificationCode;

    @Override
    public Result sendCode(String phone, String clientIp) {
        if (RegexUtils.isPhoneInvalid(phone)) {
            return Result.fail("手机号格式错误");
        }

        verificationCodeRateLimiter.check(phone, clientIp);

        String code = RandomUtil.randomNumbers(6);
        stringRedisTemplate.opsForValue()
                .set(RedisConstants.LOGIN_CODE_KEY + phone, code, 2, TimeUnit.MINUTES);

        if (logVerificationCode) {
            log.info("开发环境短信验证码：{}", code);
        } else {
            log.info("短信验证码已生成，phoneSuffix={}", phone.substring(phone.length() - 4));
        }

        return Result.ok();
    }

    @Override
    @Transactional
    public Result login(LoginFormDTO loginForm) {
        return login(loginForm, "unknown");
    }

    @Override
    @Transactional
    public Result login(LoginFormDTO loginForm, String clientIp) {
        String code = loginForm.getCode();
        String phone = loginForm.getPhone();

        if (RegexUtils.isPhoneInvalid(phone)) {
            return Result.fail("手机号格式错误");
        }

        if (!verificationCodeRateLimiter.verifyAndConsumeCode(phone, code, clientIp)) {
            return Result.fail("验证码不一致，请重新输入");
        }

        User user = query().eq("phone", phone).one();
        if (user == null) {
            user = createUserWithPhone(phone);
        }
        if (Integer.valueOf(0).equals(user.getStatus())) {
            return Result.fail("该账号已被禁用");
        }

        if ("USER".equals(user.getRole())
                && phone.equals(bootstrapAdminPhone)
                && Boolean.TRUE.equals(stringRedisTemplate.opsForValue().setIfAbsent(
                        SECURITY_BOOTSTRAP_ADMIN_LOCK, "1", 30, TimeUnit.SECONDS))) {
            if (query().eq("role", "ADMIN").count() == 0
                    && update().set("role", "ADMIN").eq("id", user.getId()).update()) {
                user.setRole("ADMIN");
                log.warn("Bootstrap administrator granted, userId={}", user.getId());
            }
        }

        UserDTO userDTO = BeanUtil.copyProperties(user, UserDTO.class);
        userDTO.setPrincipalType(JwtService.PRINCIPAL_USER);
        String token = jwtService.createToken(userDTO);
        return Result.ok(token);
    }

    @Override
    public Result sign() {
        Long userId = UserHolder.getUser().getId();
        LocalDateTime now = LocalDateTime.now();
        String keySuffix = now.format(DateTimeFormatter.ofPattern(":yyyyMM"));
        String key = USER_SIGN_KEY + userId + keySuffix;
        int dayOfMonth = now.getDayOfMonth();
        stringRedisTemplate.opsForValue().setBit(key, dayOfMonth - 1, true);
        return Result.ok();
    }

    @Override
    public Result signCount() {
        return signCount(LocalDate.now());
    }

    @Override
    public Result signMonthDays() {
        return signMonthDays(LocalDate.now());
    }

    /** Visible for deterministic month-calendar tests. */
    Result signMonthDays(LocalDate today) {
        Long userId = UserHolder.getUser().getId();
        YearMonth month = YearMonth.from(today);
        int daysInMonth = month.lengthOfMonth();
        String key = USER_SIGN_KEY + userId + month.format(DateTimeFormatter.ofPattern(":yyyyMM"));
        List<Long> result = stringRedisTemplate.opsForValue()
                .bitField(key, BitFieldSubCommands.create()
                        .get(BitFieldSubCommands.BitFieldType.unsigned(daysInMonth))
                        .valueAt(0));
        long bits = result == null || result.isEmpty() || result.get(0) == null
                ? 0L : result.get(0);
        List<Integer> signedDays = new ArrayList<>();
        for (int day = 1; day <= daysInMonth; day++) {
            if (((bits >>> (daysInMonth - day)) & 1L) == 1L) {
                signedDays.add(day);
            }
        }
        return Result.ok(signedDays);
    }

    /** Visible for deterministic month-boundary tests. */
    Result signCount(LocalDate today) {
        Long userId = UserHolder.getUser().getId();
        YearMonth month = YearMonth.from(today);
        int daysToRead = today.getDayOfMonth();
        int total = 0;

        for (int inspectedMonths = 0; inspectedMonths < 1200; inspectedMonths++) {
            String key = USER_SIGN_KEY + userId + month.format(
                    DateTimeFormatter.ofPattern(":yyyyMM"));
            List<Long> result = stringRedisTemplate.opsForValue()
                    .bitField(key, BitFieldSubCommands.create()
                            .get(BitFieldSubCommands.BitFieldType.unsigned(daysToRead))
                            .valueAt(0));
            long bits = result == null || result.isEmpty() || result.get(0) == null
                    ? 0L : result.get(0);
            int currentSegment = trailingOnes(bits, daysToRead);
            total += currentSegment;
            if (currentSegment < daysToRead) {
                break;
            }
            month = month.minusMonths(1);
            daysToRead = month.lengthOfMonth();
        }
        return Result.ok(total);
    }

    private int trailingOnes(long bits, int limit) {
        int count = 0;
        while (count < limit && (bits & 1L) == 1L) {
            count++;
            bits >>>= 1;
        }
        return count;
    }

    private User createUserWithPhone(String phone) {
        User user = new User();
        user.setPhone(phone);
        user.setNickName(SystemConstants.USER_NICK_NAME_PREFIX + RandomUtil.randomString(10));
        save(user);
        return user;
    }
}
