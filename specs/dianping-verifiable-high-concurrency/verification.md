# 验证报告

验证日期：2026-08-31

## 本机已通过

| 门禁 | 实际结果 |
| --- | --- |
| `mvn -q test` | 退出码 0；发现 29 个测试，20 个执行通过，9 个按条件跳过，0 failure / 0 error |
| `npm test` | 2 个测试文件、4 个测试全部通过 |
| `npm run build` | TypeScript 类型检查与 Vite 生产构建通过，419 个模块完成转换 |
| `npm run test:e2e` | Chromium 1 个生产模式 E2E 通过 |
| YAML 静态解析 | Compose 与 GitHub Actions 共 6 个 YAML 文件解析通过 |
| Bash 静态检查 | Git Bash `bash -n` 检查 5 个性能脚本通过 |
| `git diff --check` | 通过；仅报告 Windows CRLF 转换提示，无空白错误 |

## 已实现但本机未运行

本机没有可用 Docker daemon，因此以下门禁没有伪造为通过：

- Testcontainers 的 MySQL、Redis、RabbitMQ 基础设施测试；
- 三套独立 Redis 的 MultiLock 与 RLock watchdog 集成测试；
- `docker compose config`、容器镜像构建与 Trivy 安全扫描；
- 缓存冷热、秒杀、Refresh Token 的四个 k6 场景；
- HLL 百万样本误差与 Redis `MEMORY USAGE` 容量实验。

这些检查已经接入 `.github/workflows/ci.yml` 和手动
`.github/workflows/performance.yml`。性能工作流会预热一次、正式运行三次并输出中位数；
尚未产生任何可用于简历的性能数字。

## 条件跳过说明

9 个跳过测试中，5 个是原项目手工数据装载/令牌生成工具，3 个依赖 Docker，1 个容量实验
需要显式 `hmdp.capacity=true`。跳过项与本机环境和显式门禁条件一致，不属于测试失败。
