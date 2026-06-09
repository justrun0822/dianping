package com.hmdp.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class DatabaseConstraintInitializer implements ApplicationRunner {

    private static final String ORDER_UNIQUE_INDEX = "uk_user_voucher";

    @Resource
    private JdbcTemplate jdbcTemplate;

    @Override
    public void run(ApplicationArguments args) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.statistics "
                        + "WHERE table_schema = DATABASE() "
                        + "AND table_name = 'tb_voucher_order' "
                        + "AND index_name = ?",
                Integer.class,
                ORDER_UNIQUE_INDEX);
        if (count != null && count > 0) {
            return;
        }
        jdbcTemplate.execute(
                "ALTER TABLE tb_voucher_order "
                        + "ADD UNIQUE INDEX uk_user_voucher(user_id, voucher_id)");
    }
}
