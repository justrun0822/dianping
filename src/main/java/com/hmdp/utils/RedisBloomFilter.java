package com.hmdp.utils;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static com.hmdp.utils.RedisConstants.SHOP_BLOOM_KEY;
import static com.hmdp.utils.RedisConstants.SHOP_BLOOM_READY_KEY;
import static com.hmdp.utils.RedisConstants.SHOP_BLOOM_REBUILD_LOCK;
import static com.hmdp.utils.RedisConstants.SHOP_BLOOM_BUILDING_KEY;

/**
 * 基于 Redis Bitmap 实现的店铺 ID 布隆过滤器。
 *
 * <p>布隆过滤器用于解决缓存穿透：
 *
 * <ul>
 *   <li>判断结果为“不存在”时，数据一定不存在，可以直接拒绝请求。</li>
 *   <li>判断结果为“可能存在”时，数据可能存在，也可能是假阳性，需要继续查缓存。</li>
 * </ul>
 *
 * <p>布隆过滤器不会保存完整 ID，只会把多个哈希位置设置为 1，因此空间占用较小。
 * 当前实现使用双重哈希生成多个位置，并将位图保存在 Redis 中，便于多个应用实例共享。
 */
@Component
public class RedisBloomFilter {

    /**
     * 保存店铺 ID 哈希位的 Redis Bitmap Key。
     */
    private static final String SHOP_FILTER_KEY = SHOP_BLOOM_KEY;

    /**
     * 初始化完成标记。
     *
     * <p>过滤器尚未初始化时不能直接判定 ID 不存在，否则会误伤真实数据。
     */
    private static final String SHOP_FILTER_READY_KEY = SHOP_BLOOM_READY_KEY;

    /**
     * 预计最多写入的店铺数量。
     */
    private static final DefaultRedisScript<Long> SWAP_SCRIPT;
    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT;

    static {
        SWAP_SCRIPT = new DefaultRedisScript<>();
        SWAP_SCRIPT.setLocation(new ClassPathResource("swapBloomFilter.lua"));
        SWAP_SCRIPT.setResultType(Long.class);
        UNLOCK_SCRIPT = new DefaultRedisScript<>();
        UNLOCK_SCRIPT.setLocation(new ClassPathResource("unlockByOwner.lua"));
        UNLOCK_SCRIPT.setResultType(Long.class);
    }

    private final StringRedisTemplate stringRedisTemplate;
    private final long expectedInsertions;
    private final double falsePositiveRate;

    public RedisBloomFilter(
            StringRedisTemplate stringRedisTemplate,
            @Value("${hmdp.bloom.shop.expected-insertions:100000}") long expectedInsertions,
            @Value("${hmdp.bloom.shop.false-positive-rate:0.01}") double falsePositiveRate) {
        if (expectedInsertions <= 0) {
            throw new IllegalArgumentException("Bloom expected insertions must be greater than zero");
        }
        if (falsePositiveRate <= 0 || falsePositiveRate >= 1) {
            throw new IllegalArgumentException("Bloom false-positive rate must be between zero and one");
        }
        this.stringRedisTemplate = stringRedisTemplate;
        this.expectedInsertions = expectedInsertions;
        this.falsePositiveRate = falsePositiveRate;
    }

    /**
     * 将一个店铺 ID 加入过滤器。
     *
     * <p>新增店铺后必须调用该方法，否则过滤器可能把新店铺误判为不存在。
     */
    public void addShop(Long shopId) {
        String buildingKey = stringRedisTemplate.opsForValue().get(SHOP_BLOOM_BUILDING_KEY);
        if (buildingKey != null && !buildingKey.isBlank()) {
            add(buildingKey, shopId.toString(), expectedInsertions, falsePositiveRate);
        }
        add(
                SHOP_FILTER_KEY,
                shopId.toString(),
                expectedInsertions,
                falsePositiveRate);
        String buildingAfter = stringRedisTemplate.opsForValue().get(SHOP_BLOOM_BUILDING_KEY);
        if (buildingAfter != null && !buildingAfter.isBlank()
                && !buildingAfter.equals(buildingKey)) {
            add(buildingAfter, shopId.toString(), expectedInsertions, falsePositiveRate);
        }
    }

    /**
     * 判断店铺 ID 是否可能存在。
     *
     * @return false 表示一定不存在；true 表示可能存在，需要继续查询缓存或数据库
     */
    public boolean mightContainShop(Long shopId) {
        // 初始化未完成时选择放行。这样最多增加数据库压力，但不会错误拒绝真实店铺。
        if (Boolean.FALSE.equals(stringRedisTemplate.hasKey(SHOP_FILTER_READY_KEY))) {
            return true;
        }
        return mightContain(
                SHOP_FILTER_KEY,
                shopId.toString(),
                expectedInsertions,
                falsePositiveRate);
    }

    /**
     * 标记过滤器已经完成全量初始化。
     */
    public void markShopFilterReady() {
        stringRedisTemplate.opsForValue().set(SHOP_FILTER_READY_KEY, "1");
    }

    /** Rebuilds a complete temporary bitmap and atomically swaps it into service. */
    public boolean rebuildShopFilter(Collection<Long> shopIds) {
        String owner = UUID.randomUUID().toString();
        Boolean locked = stringRedisTemplate.opsForValue().setIfAbsent(
                SHOP_BLOOM_REBUILD_LOCK, owner, 5, TimeUnit.MINUTES);
        if (!Boolean.TRUE.equals(locked)) {
            return false;
        }
        String temporaryKey = SHOP_FILTER_KEY + ":building:" + owner;
        try {
            // Readers fail open while the new bitmap is incomplete.
            stringRedisTemplate.opsForValue().set(
                    SHOP_BLOOM_BUILDING_KEY, temporaryKey, 5, TimeUnit.MINUTES);
            stringRedisTemplate.delete(SHOP_FILTER_READY_KEY);
            addAll(temporaryKey, shopIds);
            stringRedisTemplate.execute(
                    SWAP_SCRIPT,
                    List.of(temporaryKey, SHOP_FILTER_KEY, SHOP_FILTER_READY_KEY,
                            SHOP_BLOOM_BUILDING_KEY));
            return true;
        } catch (RuntimeException e) {
            stringRedisTemplate.delete(temporaryKey);
            stringRedisTemplate.delete(SHOP_BLOOM_BUILDING_KEY);
            throw e;
        } finally {
            stringRedisTemplate.execute(
                    UNLOCK_SCRIPT, List.of(SHOP_BLOOM_REBUILD_LOCK), owner);
        }
    }

    /**
     * 计算元素的全部位图位置，并把对应 Bit 设置为 1。
     */
    private void add(
            String key,
            String value,
            long expectedInsertions,
            double falsePositiveRate) {
        BloomParameters parameters =
                BloomParameters.of(expectedInsertions, falsePositiveRate);
        for (long offset : offsets(value, parameters)) {
            stringRedisTemplate.opsForValue().setBit(key, offset, true);
        }
    }

    /** Writes a rebuild batch through one Redis pipeline instead of one network trip per bit. */
    private void addAll(String key, Collection<Long> shopIds) {
        BloomParameters parameters = BloomParameters.of(expectedInsertions, falsePositiveRate);
        byte[] serializedKey = stringRedisTemplate.getStringSerializer().serialize(key);
        stringRedisTemplate.executePipelined((RedisCallback<Object>) connection -> {
            for (Long shopId : shopIds) {
                if (shopId == null) {
                    continue;
                }
                for (long offset : offsets(shopId.toString(), parameters)) {
                    connection.stringCommands().setBit(serializedKey, offset, true);
                }
            }
            return null;
        });
    }

    /**
     * 检查元素对应的全部 Bit。
     *
     * <p>只要有任意一位为 0，该元素就一定没有加入过过滤器；
     * 所有位都是 1 时只能说明“可能加入过”。
     */
    private boolean mightContain(
            String key,
            String value,
            long expectedInsertions,
            double falsePositiveRate) {
        BloomParameters parameters =
                BloomParameters.of(expectedInsertions, falsePositiveRate);
        for (long offset : offsets(value, parameters)) {
            if (!Boolean.TRUE.equals(
                    stringRedisTemplate.opsForValue().getBit(key, offset))) {
                return false;
            }
        }
        return true;
    }

    /**
     * 使用双重哈希生成 k 个 Bitmap 偏移量。
     *
     * <p>公式为 {@code hash1 + i * hash2}。相比真正执行 k 种不同哈希算法，
     * 双重哈希计算成本更低，同时能满足布隆过滤器的位置离散需求。
     */
    private long[] offsets(String value, BloomParameters parameters) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        long hash1 = fnv1a64(bytes);
        long hash2 = mix64(hash1);
        long[] offsets = new long[parameters.hashFunctions];

        for (int i = 0; i < parameters.hashFunctions; i++) {
            long combined = hash1 + i * hash2;

            // 清除符号位后对位图长度取模，保证偏移量合法。
            offsets[i] = (combined & Long.MAX_VALUE) % parameters.bitSize;
        }
        return offsets;
    }

    /**
     * FNV-1a 64 位哈希，作为第一个基础哈希值。
     */
    private long fnv1a64(byte[] bytes) {
        long hash = 0xcbf29ce484222325L;
        for (byte value : bytes) {
            hash ^= value & 0xff;
            hash *= 0x100000001b3L;
        }
        return hash;
    }

    /**
     * 对第一个哈希值再次混合，生成第二个基础哈希值。
     */
    private long mix64(long value) {
        value = (value ^ (value >>> 33)) * 0xff51afd7ed558ccdL;
        value = (value ^ (value >>> 33)) * 0xc4ceb9fe1a85ec53L;
        return value ^ (value >>> 33);
    }

    /**
     * 根据预计数据量和假阳性率计算位图长度 m 与哈希函数数量 k。
     */
    private static class BloomParameters {
        private final long bitSize;
        private final int hashFunctions;

        private BloomParameters(long bitSize, int hashFunctions) {
            this.bitSize = bitSize;
            this.hashFunctions = hashFunctions;
        }

        private static BloomParameters of(
                long expectedInsertions,
                double falsePositiveRate) {
            // m = -n * ln(p) / (ln(2)^2)
            long bitSize = Math.max(
                    64L,
                    (long) Math.ceil(
                            -expectedInsertions * Math.log(falsePositiveRate)
                                    / (Math.log(2) * Math.log(2))));

            // k = m / n * ln(2)
            int hashFunctions = Math.max(
                    1,
                    (int) Math.round(
                            (double) bitSize / expectedInsertions * Math.log(2)));
            return new BloomParameters(bitSize, hashFunctions);
        }
    }
}
