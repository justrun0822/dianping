# 分布式锁详细设计分析

## 1. 总体设计

项目中存在三套锁实现，但实际承担核心业务的是 Redisson：

| 锁实现 | 使用场景 | 当前状态 |
|---|---|---|
| Redisson `RLock` | 秒杀一人一单 | 正在使用 |
| Redisson `MultiLock` | 多 Redis 节点联合加锁 | 已支持配置，默认未启用 |
| Redis `SET NX EX` 简化锁 | 店铺缓存异步重建 | 正在使用 |
| `SimpleRedisLock` + Lua | 自研分布式锁示例 | 当前未被业务调用 |

分布式锁主要用于两个场景：

1. 秒杀订单消费时，串行化同一用户对同一张优惠券的处理。
2. 店铺缓存逻辑过期时，只允许一个线程异步重建缓存。

## 2. 核心文件

| 文件 | 职责 |
|---|---|
| `VoucherOrderServiceImpl.java` | 秒杀订单落库时获取和释放 Redisson 锁 |
| `DistributedLockManager.java` | 根据 Redis 节点数量返回普通锁或 MultiLock |
| `RedissonConfig.java` | 创建主要 Redisson 客户端 |
| `application.yaml` | 本地 Redisson 地址和密码配置 |
| `application-prod.yaml` | Docker 环境 Redisson 配置 |
| `CacheClient.java` | 使用简化 Redis 锁保护缓存重建 |
| `SimpleRedisLock.java` | 自研分布式锁示例 |
| `ILock.java` | 自研锁接口 |
| `unLock.lua` | 比较锁标识并原子解锁 |

## 3. 秒杀分布式锁

### 3.1 为什么需要锁？

秒杀资格已通过 Lua 保证 Redis 层的一人一单，但 RabbitMQ 默认提供至少一次投递语义。

出现以下情况时，订单消息可能被重复处理：

- 消费者处理成功，但 ACK 丢失。
- 消费者处理过程中重启。
- 网络异常导致消息重新投递。
- 多个消费者同时收到重复订单消息。

因此，消费者落库前需要防止：

```text
同一用户 + 同一优惠券
被多个线程同时处理
```

### 3.2 锁 Key 设计

秒杀订单使用的锁名为：

```java
String lockName = "lock:order:"
        + voucherOrder.getUserId()
        + ":"
        + voucherOrder.getVoucherId();
```

最终格式：

```text
lock:order:{userId}:{voucherId}
```

这种锁粒度允许：

- 同一用户抢同一张券：串行执行。
- 不同用户抢同一张券：并行执行。
- 同一用户抢不同优惠券：并行执行。

如果锁只使用 `voucherId`，所有抢同一张券的用户都会串行，系统吞吐量会明显下降。

### 3.3 获取锁

消费者使用：

```java
locked = lock.tryLock(1, TimeUnit.SECONDS);
```

含义是：

- 最多等待 1 秒获取锁。
- 1 秒内获取成功则继续创建订单。
- 获取失败则抛出异常，当前消息进入死信处理流程。

当前调用没有显式指定租约时间，因此普通 Redisson `RLock` 会使用看门狗机制。

### 3.4 看门狗自动续期

Redisson 普通锁在未指定 `leaseTime` 时，大致按以下方式工作：

1. 获取锁时设置默认租期。
2. 当前业务线程仍持有锁时，后台定期续期。
3. 业务执行时间超过初始租期时，锁不会提前释放。
4. 进程崩溃或线程无法继续续期后，锁最终自动过期。

看门狗解决了两个问题：

- 固定锁租期过短，业务未完成锁就过期。
- 不设置过期时间，应用崩溃后产生永久死锁。

### 3.5 锁内业务

获得锁后依次执行：

```text
检查订单 ID 是否已经存在
    ↓
检查用户是否已经购买该优惠券
    ↓
数据库条件扣减库存
    ↓
保存订单
```

该方法使用：

```java
@Transactional
```

所以数据库库存扣减和订单插入处于同一事务中。

### 3.6 安全释放锁

项目在 `finally` 中释放锁：

```java
if (locked && lock.isHeldByCurrentThread()) {
    lock.unlock();
}
```

这里进行了两层判断：

- `locked`：当前代码确实成功获得过锁。
- `isHeldByCurrentThread()`：锁目前仍由当前线程持有。

这样可以避免：

- 未获得锁却调用 `unlock()`。
- 当前线程已经不再持有锁时错误解锁。
- 抛出 `IllegalMonitorStateException`。

### 3.7 完整调用流程

```mermaid
flowchart TD
    A["RabbitMQ 收到订单消息"] --> B["生成用户券锁名"]
    B --> C["DistributedLockManager.getLock"]
    C --> D{"1 秒内获取锁？"}
    D -->|"否"| E["抛出异常并进入死信流程"]
    D -->|"是"| F{"订单 ID 已存在？"}
    F -->|"是"| G["幂等返回"]
    F -->|"否"| H{"用户已购买？"}
    H -->|"是"| G
    H -->|"否"| I["数据库条件扣减库存"]
    I --> J{"扣减成功？"}
    J -->|"否"| E
    J -->|"是"| K["保存订单"]
    K --> L["事务提交"]
    G --> M["finally 检查锁归属"]
    L --> M
    M --> N["释放锁"]
```

## 4. MultiLock 设计

`DistributedLockManager` 读取：

```yaml
hmdp:
  redisson:
    addresses: redis://localhost:6380
```

### 4.1 单节点模式

只有一个地址时：

```java
return clients.get(0).getLock(name);
```

返回普通 `RLock`。

这是当前项目默认运行模式。

### 4.2 多节点模式

可以通过逗号配置多个独立 Redis 地址：

```text
redis://node1:6379,redis://node2:6379,redis://node3:6379
```

项目会：

1. 为每个地址创建独立的 `RedissonClient`。
2. 在每个节点创建一把同名锁。
3. 将锁组合成 `RedissonMultiLock`。

```java
RLock[] locks = clients.stream()
        .map(client -> client.getLock(name))
        .toArray(RLock[]::new);

return new RedissonMultiLock(locks);
```

MultiLock 获取成功意味着组合中的锁都获取成功。

### 4.3 客户端生命周期

Spring 管理的第一个 `RedissonClient` 通过：

```java
@Bean(destroyMethod = "shutdown")
```

在应用关闭时自动释放资源。

额外创建的客户端通过：

```java
@PreDestroy
```

统一执行 `shutdown()`。

这样可以避免 Netty 线程和 Redis 连接泄漏。

### 4.4 MultiLock 的边界

MultiLock 不是 Redis 主从复制一致性的万能解决方案。

需要注意：

- 它更适合多个相互独立的 Redis 实例。
- 不应简单把同一主从集群的主节点和只读从节点都用于加锁。
- 节点故障或网络分区时，锁的可用性会下降。
- 所有锁都获取成功才算成功，对节点可用性要求较高。

当前默认环境只有一个 Redis，因此准确表述应该是：

> 项目默认使用 Redisson 单节点可重入锁，并支持通过配置多个独立 Redis 节点启用 MultiLock。

不能表述为项目默认运行在 MultiLock 模式。

## 5. 缓存重建锁

缓存重建锁位于：

```text
CacheClient.java
```

锁 Key：

```text
lock:shop:{shopId}
```

加锁方式：

```java
stringRedisTemplate.opsForValue()
        .setIfAbsent(
                key,
                "1",
                RedisConstants.LOCK_SHOP_TTL,
                TimeUnit.SECONDS);
```

等价于：

```redis
SET lock:shop:{shopId} 1 NX EX 10
```

### 5.1 使用目的

店铺缓存逻辑过期后，大量请求可能同时发现数据过期。

项目只允许一个请求获得锁并执行异步缓存重建：

```text
获得锁的线程：异步查询数据库并重建缓存
未获得锁的线程：直接返回旧缓存
```

这样可以避免热点 Key 失效后大量请求同时访问数据库。

### 5.2 为什么使用轻量锁？

缓存重建锁的业务特点是：

- 临界区只负责触发一次缓存重建。
- 获取失败的请求无需等待。
- 获取失败仍然可以返回旧缓存。
- 锁丢失不会直接破坏核心业务数据。

因此这里使用了简单的 `SET NX EX`，而不是复杂的阻塞锁。

### 5.3 当前缺陷

锁值固定为：

```text
1
```

释放锁时直接执行：

```java
stringRedisTemplate.delete(key);
```

存在以下风险：

```text
线程 A 获得锁
    ↓
线程 A 重建超过 10 秒
    ↓
锁自动过期
    ↓
线程 B 获得同名锁
    ↓
线程 A 执行 DEL
    ↓
错误删除线程 B 的锁
```

这个问题称为误删其他线程的锁。

### 5.4 改进方案

方案一：使用唯一锁标识。

```text
锁值 = JVM UUID + 线程 ID
```

解锁时通过 Lua 原子判断：

```lua
if redis.call('get', KEYS[1]) == ARGV[1] then
    return redis.call('del', KEYS[1])
end
return 0
```

方案二：直接使用 Redisson `RLock`。

Redisson 可以提供：

- 锁所有权校验。
- 可重入。
- 看门狗自动续期。
- Lua 原子解锁。

## 6. 自研 SimpleRedisLock

相关文件：

- `SimpleRedisLock.java`
- `ILock.java`
- `unLock.lua`

### 6.1 加锁标识

锁值由以下两部分组成：

```text
JVM 随机 UUID + 当前线程 ID
```

代码：

```java
private static final String ID_PREFIX =
        UUID.randomUUID().toString(true) + "-";
```

最终线程标识：

```java
String threadId =
        ID_PREFIX + Thread.currentThread().getId();
```

JVM UUID 用于区分不同应用实例，线程 ID 用于区分同一个实例中的不同线程。

### 6.2 获取锁

```java
stringRedisTemplate.opsForValue()
        .setIfAbsent(
                KEY_PREFIX + name,
                threadId,
                timeoutSec,
                TimeUnit.SECONDS);
```

对应：

```redis
SET key threadId NX EX timeout
```

`NX` 保证只有不存在时才能写入，`EX` 防止应用崩溃产生永久死锁。

### 6.3 为什么不能先 GET 再 DEL？

错误实现：

```text
GET lock
判断是否属于当前线程
DEL lock
```

GET 和 DEL 是两条独立命令。

可能发生：

```text
线程 A GET，发现锁属于自己
线程 A 暂停
锁过期
线程 B 获得同名锁
线程 A 执行 DEL
线程 B 的锁被删除
```

因此必须使用 Lua 将判断和删除作为原子操作执行。

### 6.4 Lua 安全解锁

```lua
if redis.call('get', KEYS[1]) == ARGV[1] then
    return redis.call('del', KEYS[1])
end
return 0
```

只有 Redis 中保存的线程标识与当前线程一致时，才删除锁。

### 6.5 当前状态和不足

这套锁当前未被实际业务调用，主要是教学示例。

它还存在以下不足：

1. 不支持可重入。
2. 不支持自动续期。
3. 固定租期过短时可能提前释放。
4. `KEY_PREFIX = "lock"` 缺少冒号，Key 可读性较差。
5. Java 加载的是 `unlock.lua`，实际文件名是 `unLock.lua`。

Windows 文件系统通常不区分大小写，但 Linux 区分大小写，容器部署时可能无法找到脚本。

## 7. 多层一人一单保障

分布式锁不是唯一的数据正确性保障。

当前秒杀采用：

```text
Redis Lua + Set
    ↓
Redisson 用户券锁
    ↓
数据库重复查询
    ↓
数据库唯一索引
```

### 7.1 Redis Lua

请求入口通过 Redis Set 判断用户是否已经抢购，并原子记录购买资格。

### 7.2 Redisson 锁

消费者串行化同一用户同一优惠券的消息处理。

### 7.3 数据库查询

锁内再次检查订单是否存在，处理 RabbitMQ 重复投递。

### 7.4 数据库唯一索引

```sql
UNIQUE INDEX uk_user_voucher(user_id, voucher_id)
```

唯一索引是“一人一单”的最终防线。

即使 Redis、分布式锁或业务查询在极端情况下失效，数据库仍然不允许插入重复订单。

因此，分布式锁的主要作用是：

- 减少无效数据库操作。
- 串行化重复消息。
- 降低唯一索引冲突。
- 优化正常并发流程。

数据库唯一索引才是最终数据约束。

## 8. 锁与事务的关系

秒杀订单方法同时使用了分布式锁和数据库事务：

```java
@Transactional
public void createVoucherOrder(...) {
    获取锁;
    扣库存;
    保存订单;
    释放锁;
}
```

需要注意：Spring 事务通常在代理方法返回后才真正提交，而当前锁在方法内部 `finally` 中释放。

实际时序可能是：

```text
获得锁
    ↓
执行数据库操作
    ↓
释放锁
    ↓
方法返回
    ↓
事务提交
```

这意味着锁可能在事务提交前短暂释放。

当前项目还有数据库唯一索引和库存条件更新兜底，因此不会轻易产生重复订单，但严格设计中更推荐让事务先提交，再释放锁。

可选改进方式：

- 使用 `TransactionSynchronizationManager` 在事务完成回调中释放锁。
- 将事务方法拆到独立 Service，通过代理调用，在外层持锁并等待事务方法返回。
- 使用 `TransactionTemplate` 显式控制事务边界。

## 9. 锁获取失败的处理风险

当前秒杀消费者获取锁失败时：

```java
throw new IllegalStateException("Order is being processed");
```

监听器捕获异常后：

```java
basicReject(deliveryTag, false);
```

消息进入死信队列，随后执行 Redis 库存和购买资格补偿。

但是锁获取失败可能只代表：

```text
同一订单或重复消息正在被另一个消费者处理
```

并不一定代表订单最终失败。

如果另一个消费者随后成功创建订单，而当前消息进入死信队列并回滚 Redis，则可能导致：

- 数据库订单已经存在。
- Redis 库存被错误加回。
- 用户的一人一单标记被删除。

数据库唯一索引仍能阻止重复订单，但 Redis 库存可能漂移。

建议：

1. 获取锁失败时先短暂重试，而不是立即进入补偿。
2. 死信补偿前查询数据库订单是否已经存在。
3. 使用订单 ID 和状态进行精确补偿。

## 10. 配置设计

本地环境默认：

```yaml
hmdp:
  redisson:
    addresses: redis://localhost:6380
    password: ""
```

Docker 环境：

```yaml
hmdp:
  redisson:
    addresses: redis://redis:6379
```

也可以通过环境变量覆盖：

```text
REDISSON_ADDRESSES
REDIS_PASSWORD
```

多个地址使用逗号分隔：

```text
REDISSON_ADDRESSES=
redis://node1:6379,redis://node2:6379,redis://node3:6379
```

## 11. 三套锁对比

| 对比项 | Redisson RLock | Redisson MultiLock | 简化缓存锁 | SimpleRedisLock |
|---|---|---|---|---|
| 当前使用 | 秒杀 | 配置多节点时 | 缓存重建 | 未使用 |
| 可重入 | 支持 | 依赖组合锁 | 不支持 | 不支持 |
| 自动续期 | 支持 | 依赖组合锁 | 不支持 | 不支持 |
| 所有权校验 | 支持 | 支持 | 不支持 | 支持 |
| 原子解锁 | 支持 | 支持 | 不支持 | Lua 支持 |
| 多节点 | 单节点 | 多独立节点 | 单 Redis | 单 Redis |
| 实现复杂度 | 低 | 中等 | 低 | 中等 |
| 适合场景 | 核心业务 | 高要求联合锁 | 非核心短任务 | 学习原理 |

## 12. 设计评价

### 优点

1. 秒杀锁粒度精确到用户和优惠券。
2. 使用 Redisson 可重入锁和看门狗续期。
3. `finally` 中校验锁归属后释放。
4. 支持多 Redis 地址组合为 MultiLock。
5. 分布式锁不作为唯一正确性保障。
6. 数据库唯一索引提供最终一人一单约束。
7. 缓存重建锁获取失败时可以直接返回旧数据，避免阻塞。

### 不足

1. 缓存重建锁可能误删其他线程的锁。
2. 锁可能在数据库事务真正提交前释放。
3. 秒杀锁获取失败后立即死信补偿可能产生错误回滚。
4. MultiLock 的节点拓扑和故障策略未明确。
5. `SimpleRedisLock` 没有实际业务调用。
6. Lua 文件名大小写存在 Linux 兼容风险。
7. 缺少锁等待时间、持锁时长和失败次数监控。

## 13. 改进优先级

### P0：正确性

1. 死信补偿前检查数据库订单是否存在。
2. 锁获取失败不要立即补偿，增加重试或状态确认。
3. 调整事务与解锁顺序，确保事务完成后再释放锁。

### P1：锁安全

1. 缓存重建锁改为 Redisson。
2. 或使用唯一锁值和 Lua 安全解锁。
3. 修正 `unLock.lua` 文件名大小写和 Java 引用。

### P2：可维护性

1. 删除未使用的 `SimpleRedisLock`，或补充测试并正式复用。
2. 将锁 Key 前缀集中到 `RedisConstants`。
3. 使用构造器注入替代部分字段注入。

### P3：可观测性

监控以下指标：

- 锁获取成功率。
- 锁等待时间。
- 锁持有时间。
- 看门狗续期异常。
- MultiLock 节点失败数。
- 缓存重建锁竞争次数。
- 秒杀锁失败进入死信的消息数。

## 14. 面试回答参考

项目中的核心分布式锁使用 Redisson 实现，主要用于秒杀订单消费阶段的一人一单控制。

锁 Key 采用 `lock:order:{userId}:{voucherId}`，粒度精确到用户和优惠券，因此同一用户对同一张券会串行处理，而不同用户或不同优惠券仍可并行。

消费者使用 `tryLock(1, TimeUnit.SECONDS)` 获取锁。因为没有指定固定租期，普通 Redisson 锁会启用看门狗自动续期，避免业务执行时间过长导致锁提前释放。业务完成后在 `finally` 中通过 `isHeldByCurrentThread()` 校验锁归属再执行解锁。

项目支持配置多个独立 Redis 地址。单节点时返回普通 `RLock`，多节点时组合为 `RedissonMultiLock`。当前默认运行环境只有一个 Redis，因此实际使用普通 Redisson 锁。

一人一单并不只依赖分布式锁，而是由 Redis Lua、Redisson 锁、数据库重复查询和 `(user_id, voucher_id)` 唯一索引共同保证。数据库唯一索引是最终约束，分布式锁主要用于串行化重复消息和减少无效数据库操作。

项目还使用 `SET NX EX` 实现缓存重建锁，避免热点店铺缓存过期后大量线程同时查询数据库。不过该简化锁没有锁所有权校验，存在超时后误删其他线程锁的风险，生产环境应改为 Redisson，或使用唯一线程标识配合 Lua 原子解锁。

当前还需要重点改进事务提交前释放锁、锁获取失败立即触发死信补偿等问题，避免在极端并发和网络异常下造成 Redis 状态漂移。
