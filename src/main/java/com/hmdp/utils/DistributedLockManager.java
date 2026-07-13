package com.hmdp.utils;

import org.redisson.Redisson;
import org.redisson.RedissonMultiLock;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;
import java.util.ArrayList;
import java.util.List;

@Component
public class DistributedLockManager {

    private final List<RedissonClient> clients = new ArrayList<>();

    public DistributedLockManager(
            RedissonClient primaryClient,
            @Value("${hmdp.redisson.addresses}") String addresses,
            @Value("${hmdp.redisson.password:}") String password) {
        clients.add(primaryClient);
        String[] configuredAddresses = addresses.split(",");
        for (int i = 1; i < configuredAddresses.length; i++) {
            Config config = new Config();
            org.redisson.config.SingleServerConfig serverConfig =
                    config.useSingleServer().setAddress(configuredAddresses[i].trim());
            if (password != null && !password.trim().isEmpty()) {
                serverConfig.setPassword(password);
            }
            clients.add(Redisson.create(config));
        }
    }

    public RLock getLock(String name) {
        if (clients.size() == 1) {
            return clients.get(0).getLock(name);
        }
        RLock[] locks = clients.stream()
                .map(client -> client.getLock(name))
                .toArray(RLock[]::new);
        return new RedissonMultiLock(locks);
    }

    @PreDestroy
    public void shutdownAdditionalClients() {
        for (int i = 1; i < clients.size(); i++) {
            clients.get(i).shutdown();
        }
    }
}
