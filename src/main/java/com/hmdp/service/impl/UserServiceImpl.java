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

import java.time.LocalDateTime;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static com.hmdp.utils.RedisConstants.SECURITY_BOOTSTRAP_ADMIN_LOCK;
import static com.hmdp.utils.RedisConstants.USER_SIGN_KEY;

/**
 * <p>
 * 服务实现类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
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

    /**
     * 发送验证码
     *
     * @param phone
     * @param session
     * @return
     */
    @Override
    public Result sendCode(String phone, String clientIp) {
        // 1. 校验手机号格式
        if (RegexUtils.isPhoneInvalid(phone)) {
            // 2. 不符合，返回错误
            return Result.fail("手机号格式错误");
        }

        verificationCodeRateLimiter.check(phone, clientIp);

        // 3. 符合，生成 6 位数字验证码
        String code = RandomUtil.randomNumbers(6);

        // 4. 保存验证码到 Redis String
        // Key:   login:code:13800138000
        // Value: 583921
        // TTL:   120 秒
        stringRedisTemplate.opsForValue()
                .set(RedisConstants.LOGIN_CODE_KEY + phone, code, 2, TimeUnit.MINUTES);

        // 5. 发送验证码
        // 当前没有对接短信平台，而是把验证码打印到后端日志。
        if (logVerificationCode) {
            log.info("开发环境短信验证码：{}", code);
        } else {
            log.info("短信验证码已生成，phoneSuffix={}", phone.substring(phone.length() - 4));
        }

        return Result.ok();
    }


    /**
     * 登录
     *
     * @param loginForm
     * @param session
     * @return
     */
    @Override
    @Transactional
    public Result login(LoginFormDTO loginForm) {
        String code = loginForm.getCode();
        String phone = loginForm.getPhone();

        // 1. 校验手机号
        if (RegexUtils.isPhoneInvalid(phone)) {
            // 2. 不符合，返回错误
            return Result.fail("手机号格式错误");
        }

        // 3. 校验验证码
        //        login:code:
        // Key:   login:code:13800138000
        // Value: 583921
        // TTL:   120 秒
        // 查询 Redis 中存储的验证码
        String cacheCode = stringRedisTemplate.opsForValue().get(RedisConstants.LOGIN_CODE_KEY + phone);
        if (cacheCode == null || !cacheCode.equals(code)) {
            return Result.fail("验证码不一致，请重新输入");
        }

        // 4. 一致，根据手机号查询用户
        User user = query().eq("phone", phone).one();

        // 5. 判断用户是否存在
        // 6. 不存在，创建新用户，保存到数据库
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
            // The Redis NX lock serializes the one-time grant across all backend instances.
            if (query().eq("role", "ADMIN").count() == 0
                    && update().set("role", "ADMIN").eq("id", user.getId()).update()) {
                user.setRole("ADMIN");
                log.warn("Bootstrap administrator granted, userId={}", user.getId());
            }
        }

        // 7. 只把必要的用户字段写入 JWT，避免携带手机号等敏感信息。
        UserDTO userDTO = BeanUtil.copyProperties(user, UserDTO.class);
        String token = jwtService.createToken(userDTO);

        // 验证码一次性使用，防止在剩余有效期内重复登录。
        stringRedisTemplate.delete(RedisConstants.LOGIN_CODE_KEY + phone);

        // 8. 返回签名后的 JWT。
        return Result.ok(token);
    }

    @Override
    public Result sign() {
        //1.获取当前登录用户
        Long userId = UserHolder.getUser().getId();
        //2.获取日期
        LocalDateTime now = LocalDateTime.now();
        //3.拼接key
        String keySuffix = now.format(DateTimeFormatter.ofPattern(":yyyyMM"));
        String key = USER_SIGN_KEY + userId + keySuffix;
        //4.获取今天是这个月的第几天
        int dayOfMonth = now.getDayOfMonth();
        //5.写入redis setbit key offset 1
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

        // Continue into the previous month only when every inspected day in the
        // current segment was signed. A missing bit naturally terminates the streak.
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

    /**
     * 根据手机号创建用户
     *
     * @param phone
     * @return
     */
    private User createUserWithPhone(String phone) {
        User user = new User();
        user.setPhone(phone);
        user.setNickName(SystemConstants.USER_NICK_NAME_PREFIX + RandomUtil.randomString(10));
        // 保存到数据库
        save(user);
        return user;

    }
}
