# 验证报告

验证日期：2026-12-30

## 本机已通过

| 门禁 | 实际结果 |
| --- | --- |
| `mvn --batch-mode test` | 退出码 0；发现 63 个测试，54 个执行通过，9 个按条件跳过，0 failure / 0 error，主代码 0 deprecation 警告 |
| `hmdp-frontend-vue`: `npm test` | 4 个测试文件、8 个测试全部通过 |
| `hmdp-frontend-vue`: `npm run build` | TypeScript 类型检查与 Vite 生产构建通过，419 个模块完成转换 |
| `hmdp-admin`: `npm run build` | TypeScript 类型检查与 Vite 生产构建通过，2276 个模块完成转换 |
| 关键脚本核查 | `perf/k6/lib/metrics.js` 业务拒绝分类与 `V1`–`V4` Flyway 迁移配置完成 |

## 已实现但本机未运行

本机没有可用 Docker daemon，因此以下门禁没有伪造为通过：

- Testcontainers 的 MySQL（含 Flyway `V1`–`V4` 校验）、Redis、RabbitMQ 基础设施测试；
- 三套独立 Redis 的 MultiLock 与 RLock watchdog 集成测试；
- `docker compose config`、三端容器镜像构建（`backend` / `frontend` / `admin`）与 Trivy 安全扫描；
- 缓存冷热、秒杀、Refresh Token 的四个 k6 场景；
- HLL 百万样本误差与 Redis `MEMORY USAGE` 容量实验。

这些检查均已接入 `.github/workflows/ci.yml` 和手动 `.github/workflows/performance.yml`。性能工作流会预热一次、正式运行三次并输出中位数；尚未产生任何可用于简历的性能数字。

## 条件跳过说明

9 个跳过测试中，5 个是原项目手工数据装载/令牌生成工具，3 个依赖 Docker，1 个容量实验需要显式 `-Dhmdp.capacity=true`。跳过项与本机环境和显式门禁条件一致，不属于测试失败。
