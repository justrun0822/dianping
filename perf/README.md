# 可复现性能与容量证据

本目录只提供测量工具，不预填任何性能结论。所有 `p50/p95/p99`、吞吐量、系统错误率、
HLL 误差和内存占用必须来自实际运行输出。业务拒绝（例如库存不足、重复下单）单独计数，
不计入 `system_error_rate`。

## 隔离边界

`docker-compose.perf.yml` 使用 `dianping-perf-*` 容器名、`dianping-perf-*-data`
专用卷和 18080/18081/16380 端口，不复用开发数据。`prepare-fixtures.sh` 会重置专用
性能库中的券 `900001`、对应订单和消息队列，因此不要把它指向其他 Compose 环境。

## 启动与准备

```bash
docker compose -f docker-compose.yml -f docker-compose.perf.yml config --quiet
docker compose -f docker-compose.yml -f docker-compose.perf.yml up -d --build mysql redis rabbitmq backend frontend
bash perf/prepare-fixtures.sh
```

脚本从基线库选择独立用户，直接向专用 Redis 写入一次性验证码，再通过真实
`POST /api/user/login` 生成 Access/Refresh 会话。生成的令牌仅写入已忽略的
`perf/data/*.json`，不会输出到日志或提交到 Git。

## 三次正式测量

每个入口先预热一次，再运行三次，并由 `report_median.py` 生成中位数报告：

```bash
bash perf/run-three.sh shop-cache
bash perf/run-three.sh shop-cache-cold
bash perf/run-three.sh seckill
bash perf/run-three.sh auth-refresh
```

- `shop-cache`：预热后的 Caffeine → Redis → MySQL 店铺详情链路。
- `shop-cache-cold`：每次运行前重启后端并删除指定店铺 L1/L2 缓存，用并发突发验证双检、
  单回源和有界等待；通过 Prometheus 的 `hmdp_cache_load_total{source="database"}` 与
  `hmdp_cache_cold_wait_timeout_total` 复核回源次数和降级次数。
- `seckill`：每个 VU 使用不同用户，只发送一次请求；每次运行后自动检查数据库/Redis
  库存非负、订单不超库存、一人一单以及数据库与 Redis 库存守恒。
- `auth-refresh`：每个 VU 使用独立 Refresh 会话，并在同一 Cookie Jar 中连续轮换，旧
  Refresh Token 不会被其他 VU 复用。

可用 `VUS`、`DURATION`、`ITERATIONS`、`SHOP_ID`、`VOUCHER_ID`、
`VOUCHER_STOCK` 调整场景。秒杀场景默认 `VUS=100`、库存 `100`；两者不一致时请同时设置
`EXPECTED_ORDERS`。结果位于 `perf/results/`，该目录只保留占位文件。

若已有已确认的基线中位数报告，可启用 p95 回归门禁：

```bash
BASELINE_REPORT=/path/to/baseline.json bash perf/run-three.sh shop-cache
```

优化后 p95 比基线恶化超过 10% 时，汇总脚本以非零状态退出。

## HLL/Bitmap 容量实验

Redis 性能实例暴露在本机 16380 端口。下面的测试创建独立临时 Key，使用
`MEMORY USAGE` 输出 HLL、Bitmap 与精确 Set 的实际占用，并断言 HLL 百万样本误差不超过 1%；
测试结束会删除实验 Key。

```bash
mvn -Dhmdp.capacity=true -Dhmdp.capacity.redisPort=16380 -Dhmdp.capacity.samples=1000000 -Dtest=UvCapacityExperimentTest test
```

本机没有 Docker 时，使用 GitHub Actions 的手动 `Performance evidence` 工作流运行上述
场景。简历或项目说明只能引用已保存的实际报告，不能引用脚本阈值或示例值作为结果。
