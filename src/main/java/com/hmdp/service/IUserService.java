package com.hmdp.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hmdp.dto.LoginFormDTO;
import com.hmdp.dto.Result;
import com.hmdp.entity.User;


/**
 * <p>
 *  服务类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
public interface IUserService extends IService<User> {

    Result sendCode(String phone, String clientIp);

    Result login(LoginFormDTO loginForm);

    default Result login(LoginFormDTO loginForm, String clientIp) {
        return login(loginForm);
    }

    Result sign();

    Result signCount();

    Result signMonthDays();
}
