# 优惠券秒杀与库存扣减模块设计分析

## 1. 模块目标

优惠券秒杀是一个典型的高并发写场景。短时间内可能有大量用户同时抢购少量优惠券，如果所有请求都直接访问 MySQL，会产生以下问题：

1. 数据库连接数和事务压力迅速上升。
2. 多个线程同时读取和修改库存，可能产生超卖。
3. 同一用户并发请求可能生成多笔订单。
4. 创建订单耗时较长，接口响应时间不稳定。
5. 消息投递或数据库处理失败时，Redis 与 MySQL 库存可能不一致。

当前项目采用以下技术组合：

| 目标 | 实现方式 |
|---|---|
| 快速生成订单 ID | Redis 全局 ID 生成器 |
| 秒杀资格预检 | Redis Lua 脚本 |
| Redis 库存预扣 | `INCRBY stock -1` |
| 一人一单预检 | Redis Set |
| 请求削峰 | RabbitMQ 异步下单 |
| 消息发布确认 | RabbitMQ Publisher Confirm |
| 消费可靠性 | 手动 ACK + 死信队列 |
| 防止并发重复处理 | Redisson 分布式锁 |
| 数据库防超卖 | `UPDATE ... SET stock = stock - 1 WHERE stock > 0` |
| 一人一单最终约束 | 数据库唯一索引 |
| 数据库原子性 | Spring `@Transactional` |
| 失败补偿 | Lua 回滚 Redis 库存和下单资格 |

## 2. 核心文件

| 文件 | 职责 |
|---|---|
| `VoucherOrderController.java` | 秒杀接口入口 |
| `VoucherOrderServiceImpl.java` | Lua 预检、消息发送、数据库下单、失败补偿 |
| `seckill.lua` | Redis 库存检查、一人一单检查和原子预扣 |
| `seckillRollback.lua` | 回滚 Redis 库存与用户下单资格 |
| `SeckillVoucherListener.java` | RabbitMQ 正常队列和死信队列消费者 |
| `QueueConfig.java` | 交换机、普通队列、死信队列及绑定关系 |
| `DistributedLockManager.java` | 普通 Redisson 锁和可配置 MultiLock |
| `RedissonConfig.java` | Redisson 客户端配置 |
| `VoucherServiceImpl.java` | 创建秒杀券并初始化 Redis 库存 |
| `SeckillDataInitializer.java` | 应用启动时恢复 Redis 库存和已下单用户集合 |
| `DatabaseConstraintInitializer.java` | 确保订单唯一索引存在 |
| `RedisIdWorker.java` | 生成全局唯一订单 ID |
| `hmdp.sql` | 秒杀库存表和订单表结构 |

## 3. 整体架构

```mermaid
flowchart LR
    A["用户发起秒杀"] --> B["生成全局订单 ID"]
    B --> C["执行 Redis Lua"]
    C -->|"库存不足/重复下单"| D["立即返回失败"]
    C -->|"预扣成功"| E["发送 RabbitMQ 消息"]
    E --> F["立即返回订单 ID"]
    E --> G["QA 正常队列"]
    G --> H["RabbitMQ 消费者"]
    H --> I["获取 Redisson 用户券锁"]
    I --> J["检查订单幂等"]
    J --> K["MySQL 条件扣减库存"]
    K --> L["保存订单"]
    L --> M["事务提交并 ACK"]
    H -->|"处理异常"| N["拒绝消息"]
    N --> O["QD 死信队列"]
    O --> P["Lua 回滚 Redis 预扣"]
```

该方案把秒杀过程拆成两个阶段：

1. **同步资格预检阶段**：Redis 快速判断用户是否有购买资格。
2. **异步订单落库阶段**：RabbitMQ 消费者完成数据库库存扣减和订单写入。

请求线程不需要等待数据库事务执行完成，因此能够快速返回订单 ID。

## 4. 秒杀券和库存初始化

### 4.1 创建秒杀券

创建秒杀券时，`VoucherServiceImpl.addSeckillVoucher()` 在一个数据库事务中完成：

1. 保存优惠券基础信息到 `tb_voucher`。
2. 保存库存和秒杀时间到 `tb_seckill_voucher`。
3. 将库存写入 Redis：

```text
seckill:stock:{voucherId} = stock
```

Redis 中的库存承担高并发请求的第一层判断和预扣功能，MySQL 中的库存仍是最终持久化库存。

### 4.2 应用启动恢复数据

`SeckillDataInitializer` 在应用启动时执行：

1. 查询全部秒杀券。
2. 使用 `SETNX` 初始化缺失的 Redis 库存。
3. 查询已有订单。
4. 将已经下单的用户恢复到 Redis Set。

用户下单资格 Key：

```text
seckill:order:{voucherId}
```

Set 成员是已经抢购该优惠券的用户 ID。

使用 `SETNX` 而不是直接覆盖库存，是为了避免应用重启时把已经预扣但尚未完成落库的 Redis 库存重置为数据库库存。

## 5. 同步秒杀请求阶段

秒杀接口为：

```text
POST /voucher-order/seckill/{voucherId}
```

入口方法是：

```java
voucherOrderService.seckillVoucher(voucherId);
```

### 5.1 获取用户 ID

用户身份从 `UserHolder` 中获取：

```java
Long userId = UserHolder.getUser().getId();
```

该接口受到登录拦截器保护，未登录用户无法进入秒杀逻辑。

### 5.2 生成订单 ID

项目使用 `RedisIdWorker` 生成全局唯一订单 ID。

订单 ID 由两部分组成：

```text
高位：当前时间戳与起始时间戳的差值
低位：Redis 按天递增的序列号
```

优点包括：

- 不依赖数据库自增主键。
- 多实例环境下不会生成重复 ID。
- ID 大体按时间递增。
- 生成 ID 时不需要开启数据库事务。

### 5.3 Lua 原子资格预检

请求线程执行 `seckill.lua`，传入：

```text
ARGV[1] = voucherId
ARGV[2] = userId
ARGV[3] = orderId
```

当前脚本中 `orderId` 已传入，但没有实际使用。

Lua 脚本按以下顺序执行：

1. 读取 Redis 库存。
2. 判断库存 Key 是否初始化。
3. 判断库存是否大于 0。
4. 判断用户是否已经下单。
5. Redis 库存减 1。
6. 将用户 ID 加入已下单 Set。

返回码：

| 返回值 | 含义 |
|---:|---|
| `0` | 预扣成功，允许进入异步下单 |
| `1` | Redis 库存不足 |
| `2` | 用户已经抢购过该优惠券 |
| `-1` | Redis 库存尚未初始化 |

### 5.4 为什么使用 Lua？

如果在 Java 中分开执行：

```text
GET stock
SISMEMBER orderKey userId
DECR stock
SADD orderKey userId
```

每条 Redis 命令本身是原子的，但命令组合不是原子的。

两个线程可能同时读取到库存为 1，然后都通过检查并扣减，导致 Redis 库存变成负数。

Redis 执行 Lua 脚本期间不会插入执行其他命令，因此库存判断、重复下单判断、扣库存和记录资格可以作为一个不可分割的操作完成。

## 6. RabbitMQ 异步下单

Lua 预扣成功后，服务创建一个只包含核心字段的订单对象：

```text
id
userId
voucherId
```

然后将订单序列化为 JSON，发送到：

```text
交换机：X
Routing Key：XA
队列：QA
```

接口在消息发送调用完成后直接返回订单 ID，不等待数据库写入。

### 6.1 异步削峰

RabbitMQ 将瞬时请求流量转换成消费者能够稳定处理的消息流量：

```text
大量秒杀请求
    ↓
Redis 快速预检
    ↓
RabbitMQ 堆积
    ↓
消费者按处理能力逐条落库
```

数据库不再直接承受请求峰值。

### 6.2 Publisher Confirm

项目启用了 RabbitMQ 发布确认：

```yaml
publisher-confirm-type: correlated
publisher-returns: true
```

每条订单消息带有 `CorrelationData`，其 ID 为订单 ID。

如果 Broker 拒绝消息、消息无法路由或确认失败，回调会执行 Redis 预扣补偿：

```text
Redis 库存 +1
从已下单 Set 中移除用户
```

同步调用 `convertAndSend()` 直接抛出异常时，也会执行同样的补偿。

## 7. RabbitMQ 队列和死信设计

队列拓扑如下：

```mermaid
flowchart LR
    X["DirectExchange X"] -->|"XA"| QA["普通队列 QA"]
    QA -->|"消费失败 basicReject"| Y["死信交换机 Y"]
    Y -->|"YD"| QD["死信队列 QD"]
```

普通队列 `QA` 配置：

```text
x-dead-letter-exchange = Y
x-dead-letter-routing-key = YD
```

正常消费者处理失败时执行：

```java
channel.basicReject(deliveryTag, false);
```

`requeue=false` 表示消息不重新进入 QA，而是根据队列死信配置进入 QD。

这样可以防止一条持续失败的消息在正常队列中无限重试，阻塞后续订单。

## 8. 数据库库存扣减

消费者调用带事务的：

```java
createVoucherOrder(voucherOrder)
```

数据库扣减语句等价于：

```sql
UPDATE tb_seckill_voucher
SET stock = stock - 1
WHERE voucher_id = ?
  AND stock > 0;
```

MyBatis-Plus 实现：

```java
seckillVoucherService.update()
        .setSql("stock = stock - 1")
        .eq("voucher_id", voucherId)
        .gt("stock", 0)
        .update();
```

### 8.1 为什么不会超卖？

库存判断和扣减在一条 SQL 中完成。

假设数据库库存只剩 1，两条并发 SQL 同时执行：

1. 第一条 SQL 成功将库存从 1 修改为 0。
2. 第二条 SQL 再判断 `stock > 0` 时不成立。
3. 第二条 SQL 影响行数为 0，下单失败。

因此数据库库存不会被扣成负数。

这种方式属于基于条件更新的乐观并发控制，不需要先查询库存，也不需要给整张表加悲观锁。

### 8.2 双层库存保护

项目同时维护 Redis 和 MySQL 库存：

| 层级 | 作用 |
|---|---|
| Redis 库存 | 高并发资格判断和快速预扣 |
| MySQL 库存 | 最终持久化库存和防超卖底线 |

正常情况下，每次成功下单会分别扣减一次 Redis 库存和 MySQL 库存。

## 9. 一人一单设计

项目使用四层机制防止重复下单。

### 9.1 Redis Set 预检

Lua 使用：

```text
SISMEMBER seckill:order:{voucherId} {userId}
```

用户已经存在时立即返回重复下单，避免消息进入 RabbitMQ。

### 9.2 Redisson 分布式锁

消费订单时创建以下锁：

```text
lock:order:{userId}:{voucherId}
```

锁的粒度是“用户 + 优惠券”，而不是全局锁。

不同用户或不同优惠券可以并行处理，同一用户对同一张券的并发消息会被串行化。

当前调用：

```java
lock.tryLock(1, TimeUnit.SECONDS);
```

表示最多等待 1 秒获取锁。没有显式指定租期时，普通 Redisson 锁会使用看门狗自动续期。

### 9.3 数据库重复查询

获得锁后再次查询：

```sql
SELECT COUNT(*)
FROM tb_voucher_order
WHERE user_id = ?
  AND voucher_id = ?;
```

如果订单已经存在，当前消息直接作为重复消息处理，不再扣库存。

### 9.4 数据库唯一索引

订单表拥有最终约束：

```sql
UNIQUE INDEX uk_user_voucher(user_id, voucher_id)
```

即使 Redis、锁或业务查询在极端情况下全部失效，数据库也不允许同一用户对同一张券插入两笔订单。

唯一索引是“一人一单”的最终防线。

## 10. 订单事务

数据库扣库存和保存订单位于同一个 `@Transactional` 方法中：

```text
开始事务
    ↓
数据库库存 -1
    ↓
插入订单
    ↓
提交事务
```

如果订单保存失败，事务会回滚库存扣减。

如果库存扣减失败，则不会尝试保存订单。

这保证 MySQL 内部满足：

```text
库存扣减成功并且订单创建成功
或
两者都不生效
```

## 11. 消费幂等

RabbitMQ 默认提供至少一次投递语义。网络异常、消费者重启或 ACK 丢失都可能导致消息重复投递。

当前项目通过以下方式实现消费幂等：

1. 按订单 ID 查询，已存在则直接返回。
2. 按用户 ID 和优惠券 ID 查询，已购买则直接返回。
3. 使用 Redisson 锁串行化同一用户同一券的消息。
4. 数据库唯一索引阻止重复插入。

消息被判断为重复后，消费者仍然执行 ACK，不会再次扣减库存。

## 12. ACK 和死信补偿

### 12.1 正常消费

订单事务成功返回后：

```java
channel.basicAck(deliveryTag, false);
```

RabbitMQ 删除消息。

### 12.2 消费失败

数据库处理或锁获取失败时：

```java
channel.basicReject(deliveryTag, false);
```

消息进入死信队列 QD。

### 12.3 死信补偿

死信消费者执行 `seckillRollback.lua`：

```text
如果用户仍在下单 Set 中：
    SREM 删除用户资格
    Redis 库存 +1
```

补偿脚本只有在 `SREM` 返回 1 时才增加库存，因此同一条失败消息重复补偿不会反复增加库存。

如果补偿失败，死信消费者执行：

```java
basicNack(deliveryTag, false, true);
```

消息重新进入死信队列，等待再次处理。

## 13. MultiLock 支持

`DistributedLockManager` 支持配置一个或多个 Redis 地址。

只有一个地址时：

```text
返回普通 Redisson RLock
```

配置多个地址时：

```text
为每个 Redis 节点创建一把锁
使用 RedissonMultiLock 组合
```

只有多个锁都成功获取时，MultiLock 才获取成功。

当前默认环境只配置一个 Redis 节点，因此实际运行使用普通 Redisson 锁；MultiLock 是可配置能力，并非默认运行形态。

## 14. 当前模块的优点

### 14.1 请求路径短

请求线程只执行：

```text
获取用户
生成 ID
执行 Lua
发送消息
返回订单 ID
```

数据库事务从请求线程中移除，有利于降低接口响应时间。

### 14.2 Redis 操作原子

Lua 将库存判断、一人一单判断、库存预扣和资格记录组合为原子操作。

### 14.3 数据库不超卖

数据库使用 `stock > 0` 条件更新，库存不会被扣成负数。

### 14.4 一人一单防线完整

Redis Set、分布式锁、业务查询和数据库唯一索引形成多层防护。

### 14.5 消息可靠性较完整

系统包含发布确认、手动 ACK、死信队列和 Redis 补偿。

### 14.6 数据库事务边界清晰

库存扣减与订单写入处于同一事务，避免只扣库存不生成订单。

## 15. 当前实现的风险与不足

### 15.1 没有校验秒杀开始和结束时间

`tb_seckill_voucher` 保存了：

```text
begin_time
end_time
```

但当前 `seckillVoucher()` 和 Lua 脚本只检查库存和重复下单，没有判断当前时间是否处于秒杀区间。

只要 Redis 库存存在，用户就可以在活动开始前或结束后下单。

建议：

- 创建秒杀券时将开始和结束时间写入 Redis。
- Lua 中使用 Redis `TIME` 获取服务器时间并完成原子校验。
- 或在执行 Lua 前查询活动时间，但该方式会增加数据库访问且存在检查后状态变化窗口。

### 15.2 Redis 与 MySQL 是双库存，无法形成分布式事务

Redis 预扣与 MySQL 扣减发生在不同阶段：

```text
Redis Lua 成功
    ↓
RabbitMQ
    ↓
MySQL 事务
```

项目使用补偿保证最终一致性，但无法做到严格的跨 Redis、RabbitMQ 和 MySQL 原子事务。

### 15.3 Publisher Confirm 存在不确定结果窗口

如果客户端没有收到 Broker ACK，并不一定代表消息没有到达 Broker。

当前确认失败会立即回滚 Redis 预扣。如果消息实际上已经进入队列，消费者仍可能成功创建订单，此时 Redis 库存和购买资格已经被恢复。

更稳妥的方案是：

- 使用本地消息表或事务消息。
- 将订单资格状态保存为明确的处理中、成功、失败状态。
- 对确认超时的消息先查询订单状态，再决定是否补偿。
- 补偿操作携带订单 ID，而不是只依据用户和优惠券。

### 15.4 ACK 异常可能触发错误补偿

消费者执行顺序是：

```text
数据库事务成功
basicAck
```

如果数据库已经提交，但 `basicAck` 因网络异常抛出异常，当前 catch 会尝试 `basicReject`。消息可能重新投递或进入死信队列，死信消费者随后回滚 Redis 预扣。

数据库中已经有订单，但 Redis 库存被加回、下单资格被删除，可能允许用户再次通过 Lua。

数据库唯一索引可以阻止重复订单，但 Redis 库存会发生漂移。

建议将“业务处理异常”和“ACK 异常”分开处理；死信补偿前先查询数据库订单是否已经存在。

### 15.5 补偿粒度没有使用订单 ID

`seckillRollback.lua` 只使用：

```text
voucherId
userId
```

虽然一人一单场景下通常足够，但无法区分同一用户同一优惠券的不同消息状态。

建议把 Redis 资格从普通 Set 改为订单状态 Hash：

```text
seckill:order:{voucherId}
userId -> orderId/status
```

补偿时先比较订单 ID，再决定是否回滚。

### 15.6 Redis 库存缺少主动对账

启动初始化使用 `SETNX`，不会覆盖已有库存。这可以保护未落库预扣，但 Redis 库存一旦因异常漂移，也不会自动根据数据库修正。

建议增加：

- Redis 与 MySQL 库存定时对账。
- 秒杀活动结束后的全量核对。
- 库存变化和补偿操作的审计日志。

### 15.7 活动创建仍存在跨存储一致性窗口

创建秒杀券时先写数据库，再写 Redis。

虽然 Redis 异常通常会抛出运行时异常并触发数据库事务回滚，但如果 Redis 写成功后数据库提交失败，Redis 中仍可能残留不存在的秒杀库存。

可通过活动发布状态、补偿删除或消息驱动初始化减少该问题。

### 15.8 消费失败没有最大重试和人工处理状态

正常队列失败后立即进入死信队列，死信补偿失败则无限重新入队。

如果 Redis 长期不可用，消息可能持续循环。

生产环境通常需要：

- 最大重试次数。
- 重试退避时间。
- 停车场队列。
- 告警和人工补偿后台。

### 15.9 `orderId` 在 Lua 中未使用

Java 将订单 ID 传给 Lua，但当前脚本没有保存订单 ID。

可以删除该参数，也可以将用户与订单 ID 的映射写入 Redis，使后续状态查询和精确补偿更容易实现。

### 15.10 接口返回的是受理成功，不是最终下单成功

接口返回订单 ID 时，订单可能仍停留在 RabbitMQ 中，数据库订单尚未创建。

前端不能把获得订单 ID 直接解释为最终成功。

建议增加订单状态查询接口：

```text
处理中
下单成功
库存不足
处理失败
```

## 16. 建议的生产级改进方案

### 16.1 引入订单状态机

Redis 或数据库中保存订单状态：

```text
RESERVED：Redis 预扣成功
PUBLISHED：消息发送成功
CREATED：数据库订单创建成功
FAILED：创建失败并完成补偿
```

所有确认、消费和补偿逻辑基于订单 ID 校验状态，避免重复补偿。

### 16.2 使用 Outbox 或事务消息

如果业务要求更高可靠性，可以使用：

- MySQL 本地消息表 + 定时投递。
- RabbitMQ 可靠消息最终一致性。
- 支持事务消息的消息中间件。

目标是避免“数据库成功但消息状态未知”或“消息成功但本地状态失败”的不确定窗口。

### 16.3 死信补偿前查询订单状态

死信消费者不应直接回滚 Redis，而应先检查：

```text
数据库订单是否存在？
    是：确认消息，不补偿
    否：执行 Redis 补偿
```

### 16.4 增加秒杀时间校验

推荐把活动开始、结束时间写入 Redis，并由 Lua 原子完成：

```text
校验活动时间
校验库存
校验一人一单
预扣库存
记录订单资格
```

### 16.5 增加库存与订单对账

定期检查：

```text
初始库存
- Redis 剩余库存
- 数据库剩余库存
- 成功订单数
- 处理中订单数
- 补偿订单数
```

发现差异后告警或自动修复。

## 17. 面试回答参考

项目的优惠券秒杀采用 Redis Lua + RabbitMQ + MySQL 的异步下单架构。

请求进入后，先通过 Redis ID Worker 生成全局订单 ID，然后执行 Lua 脚本。Lua 会原子检查 Redis 库存和用户是否已经购买，资格通过后预扣库存，并将用户加入已下单 Set。这样高并发请求只访问 Redis，不会直接冲击数据库。

预扣成功后，订单消息发送到 RabbitMQ，请求线程立即返回订单 ID。RabbitMQ 消费者通过 Redisson 用户券粒度锁串行化同一用户对同一张券的处理，再使用 `UPDATE stock = stock - 1 WHERE stock > 0` 原子扣减数据库库存，并在同一事务中保存订单。

一人一单由 Redis Set、Redisson 锁、数据库重复查询和 `(user_id, voucher_id)` 唯一索引共同保证；数据库库存的条件更新保证库存不会扣成负数。

消息侧启用了 Publisher Confirm、手动 ACK 和死信队列。消息发布失败或数据库下单失败时，通过 Lua 删除用户下单资格并恢复 Redis 库存，实现最终一致性补偿。

这套设计的优势是把高并发资格判断放到 Redis，把数据库写入流量通过 RabbitMQ 削峰，并使用数据库事务和唯一索引作为最终一致性防线。

当前仍需要进一步完善秒杀时间校验、ACK 异常后的订单状态确认、基于订单 ID 的精确补偿以及 Redis 和 MySQL 库存对账，才能达到更严格的生产级可靠性。

## 18. 模块总结

当前秒杀模块形成了较完整的高并发处理链路：

```text
Redis 负责高并发资格预检
RabbitMQ 负责异步削峰
Redisson 负责分布式并发控制
MySQL 事务负责最终订单和库存原子性
唯一索引负责一人一单最终约束
死信队列和 Lua 负责失败补偿
```

它能够有效降低数据库峰值压力，并在正常异常场景下维持最终一致性。

但系统仍属于基于补偿的最终一致性方案，不是 Redis、RabbitMQ 和 MySQL 之间的强一致事务。生产环境需要进一步引入订单状态、精确补偿、对账机制和可观测性，才能处理网络不确定性和极端故障。
