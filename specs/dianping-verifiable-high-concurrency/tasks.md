# Implementation Plan

- [x] 1. 恢复可构建基线并统一热榜接口
  - 保留当前工作区改动，修复 `BlogController` 编译错误。
  - 只保留 `/blog/hot/rank`，保留 `/blog/hot` 兼容行为。
  - _Requirements: R1, R5_

- [x] 2. 实现 Access/Refresh JWT 轮换
  - 增加 Refresh JWT、Redis 会话、原子轮换、Cookie 和注销逻辑。
  - 增加前端 single-flight 自动刷新与请求重放。
  - _Requirement: R2_

- [x] 3. 完善缓存与 Bloom Filter
  - 配置化 Bloom 参数并安全重建。
  - 完善冷启动有界等待、指标和一致性测试。
  - _Requirement: R3_

- [x] 4. 接入秒杀 RLock 和消息状态对账
  - 增加用户券粒度 RLock、锁忙 requeue、持久消息和 PENDING/PUBLISHED 对账。
  - 增加三 Redis MultiLock 演示配置。
  - _Requirement: R4_

- [x] 5. 重建并增量维护 Redis 派生数据
  - 自动恢复 GEO、关注 Set 和博客热榜。
  - 在相关事务提交后维护增量数据。
  - _Requirement: R5_

- [x] 6. 完善 Bitmap/HLL 与容量实验
  - 增加 HLL TTL、正确性测试和内存/误差采样。
  - _Requirement: R6_

- [x] 7. 建立集成测试和 k6 性能证据
  - 增加 Testcontainers 场景、独立性能 Compose、k6 脚本与手动 CI 工作流。
  - _Requirements: R1-R6_

- [x] 8. 执行门禁并形成验证报告
  - 运行本机可用门禁，明确 Docker 相关未运行项。
  - 仅将实际结果写入项目说明。
  - _Requirements: R1-R6_
