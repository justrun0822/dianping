package com.hmdp;

import com.hmdp.utils.DistributedLockManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.redisson.Redisson;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers(disabledWithoutDocker = true)
class MultiLockIntegrationTest {

    @Container
    static final GenericContainer<?> REDIS_ONE = redis();
    @Container
    static final GenericContainer<?> REDIS_TWO = redis();
    @Container
    static final GenericContainer<?> REDIS_THREE = redis();

    private DistributedLockManager manager;
    private RedissonClient primary;
    private RedissonClient competitor;

    @AfterEach
    void shutdownClients() {
        if (manager != null) {
            manager.shutdownAdditionalClients();
        }
        if (primary != null) {
            primary.shutdown();
        }
        if (competitor != null) {
            competitor.shutdown();
        }
    }

    @Test
    void multiLockRequiresEveryIndependentRedisLock() throws Exception {
        String addressOne = address(REDIS_ONE);
        String addressTwo = address(REDIS_TWO);
        String addressThree = address(REDIS_THREE);
        primary = client(addressOne, 30_000L);
        manager = new DistributedLockManager(
                primary, String.join(",", addressOne, addressTwo, addressThree), "");

        RLock multiLock = manager.getLock("integration:multi-lock");
        assertTrue(multiLock.tryLock(2, 5, TimeUnit.SECONDS));
        multiLock.unlock();

        competitor = client(addressTwo, 30_000L);
        RLock occupiedComponent = competitor.getLock("integration:multi-lock");
        occupiedComponent.lock();
        try {
            assertFalse(multiLock.tryLock(1, 1, TimeUnit.SECONDS));
        } finally {
            occupiedComponent.unlock();
        }
    }

    @Test
    void ordinaryLockWithoutLeaseIsRenewedByWatchdog() throws Exception {
        String address = address(REDIS_ONE);
        primary = client(address, 3_000L);
        competitor = client(address, 3_000L);
        manager = new DistributedLockManager(primary, address, "");

        RLock owner = manager.getLock("integration:watchdog-lock");
        owner.lock();
        try {
            TimeUnit.MILLISECONDS.sleep(4_500L);
            assertFalse(competitor.getLock("integration:watchdog-lock").tryLock());
        } finally {
            owner.unlock();
        }
        assertTrue(competitor.getLock("integration:watchdog-lock").tryLock());
        competitor.getLock("integration:watchdog-lock").unlock();
    }

    private static GenericContainer<?> redis() {
        return new GenericContainer<>(DockerImageName.parse("redis:7.4-alpine"))
                .withExposedPorts(6379);
    }

    private String address(GenericContainer<?> redis) {
        return "redis://" + redis.getHost() + ":" + redis.getMappedPort(6379);
    }

    private RedissonClient client(String address, long watchdogTimeout) {
        Config config = new Config();
        config.setLockWatchdogTimeout(watchdogTimeout);
        config.useSingleServer().setAddress(address);
        return Redisson.create(config);
    }
}
