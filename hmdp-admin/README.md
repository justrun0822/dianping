# 黑马点评管理后台

基于 Vue 3、Vite、TypeScript、Element Plus、Pinia、Axios 与 ECharts 的 PC 管理端。

## 启动

```bash
npm install
npm run dev
```

默认地址：`http://localhost:5174`

演示账号：`admin`  
演示密码：`admin123`

## 后端联调

管理端请求统一使用 `/api/admin/**`。开发环境代理在 `vite.config.ts` 中配置，默认转发到 `http://localhost:8081`。

当前黑马点评后端没有完整管理端接口，因此前端在接口失败时使用本地模拟数据，页面可以独立演示。后续补充管理端 Controller 后，可逐步把页面数据源切换到 `src/api` 中的真实接口。
