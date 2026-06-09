package com.hmdp.config;

import com.hmdp.entity.SeckillVoucher;
import com.hmdp.entity.VoucherOrder;
import com.hmdp.service.ISeckillVoucherService;
import com.hmdp.service.IVoucherOrderService;
import com.hmdp.utils.RedisConstants;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.List;

@Slf4j
@Component
@Order(1)
public class SeckillDataInitializer implements ApplicationRunner {

    @Resource
    private ISeckillVoucherService seckillVoucherService;

    @Resource
    private IVoucherOrderService voucherOrderService;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Override
    public void run(ApplicationArguments args) {
        List<SeckillVoucher> vouchers = seckillVoucherService.list();
        for (SeckillVoucher voucher : vouchers) {
            stringRedisTemplate.opsForValue().setIfAbsent(
                    RedisConstants.SECKILL_STOCK_KEY + voucher.getVoucherId(),
                    voucher.getStock().toString());
        }

        // 使用字符串列名而不是 MyBatis-Plus Lambda 列解析。
        // 项目使用的 MyBatis-Plus 3.4.3 在 JDK 17 下反射解析 SerializedLambda
        // 会受到模块系统限制；字符串列名同时兼容项目目标 JDK 8 和 IDEA 的 JDK 17。
        List<VoucherOrder> orders = voucherOrderService.query()
                .select("user_id", "voucher_id")
                .list();
        for (VoucherOrder order : orders) {
            stringRedisTemplate.opsForSet().add(
                    "seckill:order:" + order.getVoucherId(),
                    order.getUserId().toString());
        }
        log.info("Initialized {} seckill stocks and {} order qualifications",
                vouchers.size(), orders.size());
    }
}
