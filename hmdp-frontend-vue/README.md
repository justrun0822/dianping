# 黑马点评 Vue 3 移动端

基于 Vue 3、Vite、TypeScript、Vant 4、Pinia 和 Axios 的移动端 H5 项目。

## 启动

```bash
npm install
npm run dev
```

默认访问 `http://localhost:5173`。

## 后端代理

开发环境中，所有 `/api` 请求由 Vite 转发到：

```text
http://localhost:8081
```

代理配置位于 `vite.config.ts`。例如前端请求：

```text
/api/shop/1
```

实际转发为：

```text
http://localhost:8081/shop/1
```

后端未启动时，页面会自动回退到 `src/mock/data.ts` 中的演示数据。
