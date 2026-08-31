# 点评项目六项能力补齐设计

## 认证

保留现有 Spring Security `JwtAuthenticationFilter`。Access JWT 使用现有密钥和短有效期；Refresh JWT 使用独立密钥、`tokenType=refresh` 与独立 `jti`。Refresh 会话保存为 `login:refresh:{jti}`，值包含用户与会话信息，TTL 与 Refresh JWT 一致。

登录保持原返回结构，同时写入 `HttpOnly; SameSite=Strict` Cookie。`POST /user/refresh` 使用 Lua 将旧会话原子替换为新会话，刷新时重新读取用户以更新角色和公开资料。前端响应拦截器仅对 `ACCESS_TOKEN_EXPIRED` 执行 single-flight 刷新和一次重放。

## 缓存与派生数据

店铺详情继续使用 Caffeine、Redis、MySQL 两级 Cache Aside。热点数据逻辑过期后返回旧值并异步重建；冷启动使用 owner token 锁、双检和有界等待。Bloom Filter 使用配置化容量/误判率，在临时 Bitmap 完成后通过 Redis RENAME 切换，ready 缺失时查询 fail-open。

GEO、关注 Set 和博客热榜均视为 MySQL 派生数据。启动重建通过 Redis 锁串行化，分页读取、pipeline 写入临时 Key，再切换稳定 Key；事务提交后执行增量维护。热榜唯一公共接口为 `/blog/hot/rank`，`/blog/hot` 保留兼容。

## 秒杀与锁

Redis Lua 在请求线程完成预占，RabbitMQ 持久消息异步落库。消费者使用 `lock:order:{voucherId}:{userId}` RLock；`tryLock(waitTime)` 不指定 leaseTime，以启用 watchdog。锁忙异常单独 requeue，永久业务异常才补偿。

预占状态为 PENDING、PUBLISHED、SUCCEEDED、FAILED。PENDING/PUBLISHED 均保留在 ZSet；对账先检查数据库，存在订单则标记成功，否则按重试次数重投，超过上限才补偿。默认地址返回普通 RLock，多地址演示配置返回 MultiLock。

## 验证与证据

快速门禁运行纯单元测试；Docker 可用环境通过 Testcontainers 验证 Redis、MySQL、RabbitMQ、RLock/MultiLock 和派生数据。性能环境使用独立 Compose 卷与 k6，业务拒绝和系统错误分开统计。报告只呈现实测值，并标注硬件、JVM、数据规模、并发和时长。
