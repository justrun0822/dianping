package com.hmdp.config;

import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RedissonConfig {

    @Bean(destroyMethod = "shutdown")
    public RedissonClient redissonClient(
            @Value("${hmdp.redisson.addresses}") String addresses,
            @Value("${hmdp.redisson.password:}") String password) {
        String primaryAddress = addresses.split(",")[0].trim();
        Config config = new Config();
        org.redisson.config.SingleServerConfig serverConfig =
                config.useSingleServer().setAddress(primaryAddress);
        if (password != null && !password.trim().isEmpty()) {
            serverConfig.setPassword(password);
        }
        return Redisson.create(config);
    }
}
