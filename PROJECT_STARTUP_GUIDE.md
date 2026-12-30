# 黑马点评项目启动指南：Docker Compose 一键启动全套服务

本文档针对当前项目推荐的启动方式：

```text
Docker Compose 一键启动 MySQL、Redis、RabbitMQ、Spring Boot 后端、Vue 用户端前端。
```

前端采用 `hmdp-frontend-vue`，并由 Docker 构建为 nginx 静态站点镜像。

## 1. 当前启动架构

```text
Browser
  |
  | http://localhost:8080
  v
nginx frontend container
  |-- Vue 静态资源
  |-- /imgs/* 静态图片
  |
  | /api/*
  v
Spring Boot backend container
  |-- MySQL: mysql:3306
  |-- Redis: redis:6379
  |-- RabbitMQ: rabbitmq:5672
```

服务来源：

| 服务 | Compose 服务名 | 镜像/构建方式 | 宿主机访问 |
| --- | --- | --- | --- |
| MySQL | `mysql` | `mysql:8.0` | `localhost:3307` |
| Redis | `redis` | `redis:6.2` | `localhost:6380` |
| RabbitMQ | `rabbitmq` | `rabbitmq:3-management` | `localhost:5672` |
| RabbitMQ 管理页 | `rabbitmq` | `rabbitmq:3-management` | `http://localhost:15672` |
| 后端 | `backend` | 根目录 `Dockerfile` | `http://localhost:8081` |
| Vue 用户端 | `frontend` | `hmdp-frontend-vue/Dockerfile` | `http://localhost:8080` |
| Vue 管理后台 | `admin` | `hmdp-admin/Dockerfile` | `http://localhost:8082` |

## 2. 已调整的文件

当前项目已经配置为 Compose 直接构建 Vue 用户端：

```text
docker-compose.yml
hmdp-frontend-vue/Dockerfile
.dockerignore
nginx.conf
```

关键点：

- `frontend` 服务不再挂载空目录 `hmdp-frontend`。
- `frontend` 服务会执行 `npm ci && npm run build` 构建 `hmdp-frontend-vue`。
- Vue 构建产物会复制到 nginx 的 `/usr/share/nginx/html`。
- `hmdp-frontend-html/imgs` 会复制到 nginx 的 `/usr/share/nginx/html/imgs`，用于页面展示 `/imgs/...` 图片。
- nginx 会把 `/api/*` 反向代理到后端容器 `backend:8081`。
- MySQL、Redis、RabbitMQ 都配置了 healthcheck，后端会等待这些依赖健康后再启动。

## 3. 环境要求

请先确认本机已安装 Docker Desktop，并且 Docker 正常运行。

在项目根目录执行：

```powershell
cd D:\project\dianping
docker --version
docker compose version
```

如果能正常输出版本号，就可以继续。

本方式不要求你本机安装 Java、Maven、Node.js。它们会在 Docker 镜像构建阶段使用。

## 4. 一键启动

在项目根目录执行：

```powershell
cd D:\project\dianping
docker compose up -d --build
```

这条命令会完成：

- 拉取 MySQL、Redis、RabbitMQ、nginx、Node、Maven/JDK 等镜像。
- 构建 Spring Boot 后端镜像。
- 构建 Vue 用户端与管理后台 nginx 镜像。
- 启动全部容器。
- 后端启动时由 Flyway 自动按顺序执行 `V1`–`V4` 数据库迁移脚本。

首次构建会比较慢，后续会使用 Docker 缓存，速度会快很多。

## 5. 查看启动状态

执行：

```powershell
docker compose ps
```

正常情况下应看到这些服务处于 `running` 或 `Up` 状态：

```text
dianping-mysql
dianping-redis
dianping-rabbitmq
dianping-backend
dianping-frontend
dianping-admin
```

如果某个服务没有启动成功，查看日志：

```powershell
docker compose logs mysql
docker compose logs redis
docker compose logs rabbitmq
docker compose logs backend
docker compose logs frontend
```

也可以持续跟踪全部日志：

```powershell
docker compose logs -f
```

## 6. 访问地址

启动完成后访问：

```text
Vue 用户端: http://localhost:8080
Vue 管理后台: http://localhost:8082 (本地开发引导账号 admin / admin123，生产需通过 ADMIN_BOOTSTRAP_PASSWORD 注入)
后端接口: http://localhost:8081
接口文档(仅本地 dev profile): http://localhost:8081/swagger-ui.html
RabbitMQ 管理页: http://localhost:15672
```

RabbitMQ 默认账号：

```text
username: guest
password: guest
```

## 7. 登录验证码

项目没有真实接入短信平台，验证码会打印在后端日志里。

调用发送验证码接口后，查看后端日志：

```powershell
docker compose logs -f backend
```

找到类似“短信验证码发送成功”的日志，即可拿到验证码。

## 8. 重新构建前端

如果只改了 Vue 用户端代码，可以单独重新构建并启动前端：

```powershell
cd D:\project\dianping
docker compose build frontend
docker compose up -d frontend
```

或者一条命令：

```powershell
docker compose up -d --build frontend
```

## 9. 重新构建后端

如果只改了 Spring Boot 后端代码：

```powershell
cd D:\project\dianping
docker compose build backend
docker compose up -d backend
```

或者：

```powershell
docker compose up -d --build backend
```

## 10. 停止项目

停止全部容器，但保留 MySQL、Redis、RabbitMQ 数据卷：

```powershell
docker compose down
```

彻底删除容器和数据卷：

```powershell
docker compose down -v
```

注意：`down -v` 会删除数据库数据。再次启动时会重新执行初始化 SQL。

## 11. 常见问题

### 11.1 前端打开空白

先看前端容器日志：

```powershell
docker compose logs frontend
```

再确认前端镜像是否重新构建过：

```powershell
docker compose up -d --build frontend
```

当前方案不再依赖空目录 `hmdp-frontend`，所以正常访问 `http://localhost:8080` 应该能看到 Vue 用户端。

### 11.2 前端接口请求失败

Vue 前端请求的基础路径是：

```text
/api
```

nginx 中配置了：

```nginx
location /api/ {
    proxy_pass http://backend:8081/;
}
```

所以浏览器访问 `http://localhost:8080/api/user/me` 会被 nginx 转发到后端容器。

如果失败，检查：

```powershell
docker compose logs backend
docker compose logs frontend
```

### 11.3 后端连接不上 MySQL

Compose 容器内部使用的是：

```text
mysql:3306
```

宿主机访问才使用：

```text
localhost:3307
```

当前后端容器通过 `SPRING_PROFILES_ACTIVE=prod` 使用 `application-prod.yaml`，会连接 Compose 网络里的 `mysql`、`redis`、`rabbitmq`。

### 11.4 数据库没有初始化

MySQL 只有在第一次创建数据卷时才会自动执行：

```text
src/main/resources/db/hmdp.sql
```

如果之前已经启动过 MySQL，初始化脚本不会重复执行。

需要重建数据库时执行：

```powershell
docker compose down -v
docker compose up -d --build
```

### 11.5 RabbitMQ 队列不存在

队列、交换机由后端启动时自动声明。先确认后端已经启动成功：

```powershell
docker compose logs backend
```

然后打开：

```text
http://localhost:15672
```

检查是否存在：

```text
Exchange: X, Y
Queue: QA, QD
RoutingKey: XA, YD
```

### 11.6 端口被占用

如果 8080、8081、3307、6380、5672、15672 任意端口被占用，需要修改 `docker-compose.yml` 中对应的端口映射。

例如把前端从 8080 改成 8090：

```yaml
frontend:
  ports:
    - "8090:8080"
```

然后重新启动：

```powershell
docker compose up -d --build frontend
```

访问：

```text
http://localhost:8090
```

## 12. 推荐日常命令

首次启动：

```powershell
cd D:\project\dianping
docker compose up -d --build
```

查看服务：

```powershell
docker compose ps
```

查看后端日志：

```powershell
docker compose logs -f backend
```

重启后端：

```powershell
docker compose restart backend
```

重启前端：

```powershell
docker compose restart frontend
```

停止项目：

```powershell
docker compose down
```
