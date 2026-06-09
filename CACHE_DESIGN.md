# 项目缓存设计分析

## 1. 设计目标

本项目的缓存主要服务于店铺详情查询，目标包括：

1. 减少热点店铺对 MySQL 的重复访问。
2. 使用本地缓存降低 Redis 网络访问开销。
3. 拦截恶意或无效店铺 ID，防止缓存穿透。
4. 避免热点 Key 失效时大量请求同时访问数据库。
5. 分散缓存过期时间，降低大批 Key 同时失效的风险。
6. 在店铺数据更新后主动删除缓存，保证最终一致性。

核心代码：

- `CacheClient`：统一封装缓存读写、逻辑过期、空值缓存和缓存重建。
- `RedisBloomFilter`：基于 Redis Bitmap 实现店铺 ID 布隆过滤器。
- `BloomFilterInitializer`：应用启动时初始化店铺布隆过滤器。
- `CacheConfig`：创建 Caffeine 本地缓存。
- `ShopServiceImpl`：店铺查询和更新的业务入口。

## 2. 总体架构

项目采用两级缓存：

| 层级 | 实现 | 作用 |
|---|---|---|
| L1 本地缓存 | Caffeine | 进程内访问，速度快，减少 Redis 请求 |
| L2 分布式缓存 | Redis | 多实例共享，保存店铺数据和逻辑过期时间 |
| 数据源 | MySQL | 保存最终业务数据 |

店铺详情查询链路如下：

```mermaid
flowchart TD
    A["查询店铺 ID"] --> B{"Bloom Filter 判断"}
    B -->|"一定不存在"| C["直接返回店铺不存在"]
    B -->|"可能存在"| D{"Caffeine 命中"}
    D -->|"命中"| E["返回本地缓存"]
    D -->|"未命中"| F{"Redis 命中"}
    F -->|"未命中"| G["查询 MySQL"]
    G -->|"不存在"| H["写入短期空值缓存"]
    G -->|"存在"| I["写入 Redis 和 Caffeine"]
    F -->|"命中"| J{"逻辑过期"}
    J -->|"未过期"| K["写入 Caffeine 并返回"]
    J -->|"已过期"| L{"获取重建锁"}
    L -->|"成功"| M["异步查询 MySQL 并重建缓存"]
    L -->|"失败"| N["返回旧数据"]
    M --> N
```

## 3. Caffeine + Redis 两级缓存

### 3.1 本地缓存

`CacheConfig` 创建了一个全局 Caffeine Cache：

```java
Caffeine.newBuilder()
        .maximumSize(maximumSize)
        .expireAfterWrite(expireMinutes, TimeUnit.MINUTES)
        .build();
```

默认配置：

```yaml
hmdp:
  cache:
    local-maximum-size: 10000
    local-expire-minutes: 10
```

查询时首先执行：

```java
Object localValue = localCache.getIfPresent(key);
```

命中后直接返回，不再访问 Redis。这样可以降低热点数据的 Redis QPS 和网络延迟。

### 3.2 Redis 缓存

Redis Key 格式为：

```text
cache:shop:{shopId}
```

Redis 中保存的不是单纯的店铺对象，而是：

```json
{
  "data": {
    "id": 1,
    "name": "某店铺"
  },
  "expireTime": "2026-06-09T12:00:00"
}
```

其中 `expireTime` 是业务逻辑过期时间。Redis Key 本身还会设置更长的物理 TTL，作为数据清理和内存保护机制。

## 4. 缓存穿透

### 4.1 问题定义

缓存穿透是指请求查询一个数据库中不存在的数据。

由于 Redis 和 MySQL 中都没有该数据，每次请求都会绕过缓存访问数据库。攻击者如果持续请求大量随机 ID，可能耗尽数据库连接和计算资源。

```text
请求不存在的 ID
  -> Redis 未命中
  -> MySQL 未命中
  -> 下一次请求继续访问 MySQL
```

### 4.2 第一层防护：布隆过滤器

项目在查询店铺前调用：

```java
if (!redisBloomFilter.mightContainShop(id)) {
    return Result.fail("店铺不存在！");
}
```

布隆过滤器使用 Redis Bitmap 保存店铺 ID 的多个哈希位置。

应用启动时，`BloomFilterInitializer` 查询全部店铺 ID：

```java
List<Shop> shops = shopService.lambdaQuery()
        .select(Shop::getId)
        .list();
shops.forEach(shop -> redisBloomFilter.addShop(shop.getId()));
```

新增店铺时也会同步加入布隆过滤器：

```java
shopService.save(shop);
redisBloomFilter.addShop(shop.getId());
```

布隆过滤器具有以下性质：

- 判断“不存在”时，该 ID 一定不存在。
- 判断“存在”时，该 ID只是可能存在。
- 可能出现假阳性，但不会出现假阴性，前提是数据已正确初始化。

因此，大量随机无效 ID 会在访问缓存和数据库前被拦截。

当前实现的设计容量为 100000，误判率目标为 1%。

### 4.3 第二层防护：空值缓存

布隆过滤器可能误判，也可能出现过滤器尚未初始化、数据被删除等情况。因此缓存查询还实现了空值缓存。

数据库查询结果为空时：

```java
stringRedisTemplate.opsForValue().set(
        key,
        "",
        addJitter(CACHE_NULL_TTL),
        TimeUnit.MINUTES
);
```

空值默认缓存 2 分钟，并增加少量随机时间。

后续请求发现 Redis 中存在空字符串后，直接返回不存在，不再访问数据库。

### 4.4 最终效果

项目通过两层机制解决缓存穿透：

```text
Bloom Filter 拦截绝大多数无效 ID
  +
空值缓存处理 Bloom Filter 假阳性和异常边界
```

布隆过滤器节省缓存空间，空值缓存为最终兜底。

## 5. 缓存击穿

### 5.1 问题定义

缓存击穿通常发生在一个访问量很高的热点 Key 过期时。

假设某热门店铺缓存刚好失效，此时有大量并发请求：

```text
热点 Key 过期
  -> 1000 个请求同时未命中
  -> 1000 个请求同时访问 MySQL
```

这可能瞬间压垮数据库。

### 5.2 逻辑过期

项目没有在业务过期时立即删除 Redis 数据，而是在缓存对象中保存逻辑过期时间：

```java
redisData.setExpireTime(
        LocalDateTime.now().plusSeconds(unit.toSeconds(time))
);
```

读取缓存时：

- 未到逻辑过期时间：直接返回。
- 已到逻辑过期时间：仍然返回旧数据，同时尝试异步重建。

因此，即使热点 Key 已经逻辑过期，请求仍然能从 Redis 获得旧值，不会同时落到数据库。

这种方案牺牲短时间的强一致性，换取高并发下的可用性和稳定性。

### 5.3 互斥锁限制缓存重建

发现逻辑过期后，请求尝试创建 Redis 锁：

```text
lock:shop:{shopId}
```

加锁方式：

```java
SET lock:shop:{shopId} 1 NX EX 10
```

只有一个请求能够获得锁，并提交异步缓存重建任务：

```java
CACHE_REBUILD_EXECUTOR.submit(() -> {
    try {
        R value = dbFallback.apply(id);
        setWithLogicalExpire(key, value, time, unit);
    } finally {
        unLock(lockKey);
    }
});
```

其他请求获取锁失败后直接返回旧缓存，不等待数据库查询。

最终访问模型变为：

```text
大量并发请求
  -> 全部返回旧缓存
  -> 只有一个异步任务访问 MySQL
  -> 重建 Redis 和 Caffeine
```

### 5.4 异步重建

项目使用固定大小为 10 的线程池：

```java
Executors.newFixedThreadPool(10)
```

缓存重建脱离 Web 请求线程，避免数据库查询和缓存写入增加接口响应时间。

## 6. 缓存雪崩

### 6.1 问题定义

缓存雪崩是指大量缓存 Key 在相同或相近时间失效，导致请求集中访问数据库。

它与缓存击穿的区别是：

| 问题 | 影响范围 |
|---|---|
| 缓存击穿 | 单个或少量热点 Key |
| 缓存雪崩 | 大量 Key 同时失效，或者 Redis 整体不可用 |

### 6.2 TTL 随机抖动

项目通过 `addJitter()` 给缓存 TTL 增加随机值：

```java
private long addJitter(long time) {
    long bound = Math.max(1L, time / 5);
    return time + ThreadLocalRandom.current().nextLong(bound + 1);
}
```

最终 TTL 范围约为：

```text
原始 TTL ~ 原始 TTL + 20%
```

例如，30 分钟 TTL 会被分散到约 30 至 36 分钟。

即使一批缓存同时创建，它们也不会在同一秒集中失效。

### 6.3 逻辑过期与物理过期分离

店铺缓存包含两种过期时间：

| 类型 | 用途 |
|---|---|
| 逻辑过期 | 决定数据是否需要异步重建 |
| Redis 物理 TTL | 最终清理长期无访问的数据 |

物理 TTL 约为逻辑 TTL 的两倍，并增加随机抖动：

```java
long physicalSeconds = addJitter(
        Math.max(60L, logicalSeconds * 2)
);
```

这保证了数据逻辑过期后仍然保留一段时间，可以继续向用户返回旧值，而不是立即穿透到数据库。

### 6.4 两级缓存削峰

即使 Redis 短暂变慢，大量热点请求仍可能由 Caffeine 本地缓存承接。

不过，当前代码没有实现 Redis 故障时的异常降级。如果 Redis 完全不可用，缓存查询仍可能报错。因此两级缓存只能缓解部分压力，不能等同于完整的 Redis 高可用方案。

## 7. 缓存一致性

项目更新店铺时采用 Cache Aside 模式：

```java
updateById(shop);
clientClient.invalidate(CACHE_SHOP_KEY + shop.getId());
```

执行顺序是：

1. 更新 MySQL。
2. 删除当前实例的 Caffeine 缓存。
3. 删除 Redis 缓存。
4. 下一次查询重新从 MySQL 加载并写入缓存。

选择“更新数据库后删除缓存”，而不是直接更新缓存，可以减少并发覆盖和缓存结构转换带来的复杂性。

### 7.1 最终一致性窗口

该方案仍存在短暂并发窗口：

```text
请求 A 查询到旧数据库数据
请求 B 更新数据库并删除缓存
请求 A 随后把旧数据重新写入缓存
```

对于点评类店铺信息，这种短暂最终一致性通常可以接受。若业务要求更强的一致性，可增加延迟双删、消息队列删除缓存或基于 Binlog 的缓存同步。

## 8. 当前方案的边界与改进点

### 8.1 Caffeine 是实例级缓存

每个后端实例拥有独立的 Caffeine。

当前更新操作只会删除执行更新的实例中的本地缓存，其他实例可能继续持有旧数据，最长约 10 分钟。

可以通过以下方式改进：

- 使用 Redis Pub/Sub 广播本地缓存失效消息。
- 使用 RabbitMQ 发布缓存删除事件。
- 缩短本地缓存 TTL。
- 为高一致性数据不使用本地缓存。

### 8.2 本地缓存可能延迟逻辑过期检查

Caffeine 命中后会直接返回对象，不再检查 Redis 中的逻辑过期时间。

因此 Caffeine 的 10 分钟 TTL 本身也是一个数据新鲜度窗口。多实例环境下，应根据业务可接受的陈旧时间调整该值。

### 8.3 重建锁不是所有权安全锁

当前缓存锁的值固定为 `1`，释放锁时直接执行 `DEL`。

如果缓存重建超过 10 秒，原锁可能过期并被其他线程重新获得；旧线程完成后可能误删新线程的锁。

更稳妥的方案包括：

- 使用唯一线程标识作为锁值，并通过 Lua 比较后删除。
- 直接使用项目已有的 Redisson `RLock` 和看门狗续期。

### 8.4 重建线程池使用无界队列

`Executors.newFixedThreadPool(10)` 默认使用无界任务队列。

当大量不同 Key 同时需要重建时，任务可能持续堆积。生产环境建议显式创建 `ThreadPoolExecutor`，配置：

- 有界队列。
- 合理的最大线程数。
- 拒绝策略。
- 线程池指标监控。

### 8.5 布隆过滤器不支持删除

普通 Bloom Filter 不能安全删除元素。店铺删除后，其 ID 仍可能被判断为“可能存在”，但后续空值缓存可以兜底，因此不会持续穿透数据库。

如果存在大量删除场景，可考虑：

- 定期全量重建 Bloom Filter。
- 使用 Counting Bloom Filter。
- 为删除数据保留较长时间的空值缓存。

### 8.6 Bloom 配置尚未完全参数化

`application.yaml` 中配置了预期数据量和误判率，但当前 `RedisBloomFilter` 内仍使用固定的 `100000` 和 `0.01`。

后续可通过 `@ConfigurationProperties` 注入，使配置文件真正控制过滤器参数。

## 9. 三类缓存问题汇总

| 问题 | 产生原因 | 当前解决方案 | 代价或边界 |
|---|---|---|---|
| 缓存穿透 | 查询数据库不存在的数据 | Bloom Filter + 空值缓存 | Bloom 有误判；空值会占用少量空间 |
| 缓存击穿 | 热点 Key 失效后并发回源 | 逻辑过期 + Redis 互斥锁 + 异步重建 | 短时间返回旧数据 |
| 缓存雪崩 | 大量 Key 同时过期 | 随机 TTL + 逻辑/物理过期分离 + Caffeine 削峰 | Redis 整体故障仍需高可用和降级方案 |

## 10. 面试表述参考

项目针对店铺详情构建了 Caffeine 和 Redis 两级缓存。查询时先通过 Redis Bitmap 实现的 Bloom Filter 判断店铺 ID 是否可能存在，再依次查询 Caffeine 和 Redis。

针对缓存穿透，使用 Bloom Filter 拦截随机无效 ID，并使用短期空值缓存处理误判和删除数据。针对热点 Key 击穿，将店铺数据和逻辑过期时间一起写入 Redis；数据过期后请求继续返回旧值，只有获得 Redis 互斥锁的线程会异步查询数据库并重建缓存。针对缓存雪崩，为缓存物理 TTL 增加不超过 20% 的随机抖动，并将逻辑过期和物理过期分离，避免大量 Key 同时失效。

店铺更新采用 Cache Aside 模式，先更新 MySQL，再删除 Caffeine 和 Redis 缓存，使后续请求重新加载数据，实现最终一致性。
