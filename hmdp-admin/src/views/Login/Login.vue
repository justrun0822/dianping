<script setup lang="ts">
import { reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { useRoute, useRouter } from 'vue-router'
import { resolveFirstAllowedPath } from '@/router'
import { usePermissionStore } from '@/stores/permission'
import { useUserStore } from '@/stores/user'

const isDev = import.meta.env.DEV
const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const permissionStore = usePermissionStore()
const loading = ref(false)
const form = reactive({
  username: isDev ? 'admin' : '',
  password: '',
})

async function submit() {
  if (!form.username.trim() || !form.password) {
    return ElMessage.warning('请输入用户名和密码')
  }
  loading.value = true
  try {
    await userStore.login({ username: form.username.trim(), password: form.password })
    const landing = resolveFirstAllowedPath((p) => permissionStore.can(p))
    if (!landing) {
      ElMessage.error('当前账号未分配任何页面权限，请联系超级管理员')
      await userStore.logout()
      return
    }
    ElMessage.success('登录成功')
    const redirect = typeof route.query.redirect === 'string' && route.query.redirect
      ? route.query.redirect
      : landing
    await router.replace(redirect)
  } catch {
    // Error message is already surfaced by the API interceptor.
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login-page">
    <section class="login-brand">
      <div class="brand-content">
        <div class="brand-logo">黑</div>
        <h1>黑马点评管理系统</h1>
        <p>连接商户、用户与城市生活，让每一次运营决策都有数据可依。</p>
        <div class="brand-points">
          <span><el-icon><DataAnalysis /></el-icon> 实时经营数据</span>
          <span><el-icon><Shop /></el-icon> 一站式商户运营</span>
          <span><el-icon><Lock /></el-icon> 完整权限控制</span>
        </div>
      </div>
    </section>
    <section class="login-panel">
      <el-card class="login-card" shadow="never">
        <h2>欢迎回来</h2>
        <p>登录管理后台开始今天的工作</p>
        <el-form size="large" @keyup.enter="submit">
          <el-form-item>
            <el-input v-model="form.username" prefix-icon="User" placeholder="管理员账号" />
          </el-form-item>
          <el-form-item>
            <el-input v-model="form.password" prefix-icon="Lock" type="password" show-password placeholder="登录密码" />
          </el-form-item>
          <el-button type="primary" class="login-button" :loading="loading" @click="submit">登录系统</el-button>
        </el-form>
        <div v-if="isDev" class="demo-tip">本地开发默认引导账号：admin / admin123（生产环境由环境变量注入）</div>
      </el-card>
    </section>
  </div>
</template>

<style scoped lang="scss">
.login-page {
  display: grid;
  min-width: 1000px;
  min-height: 100vh;
  grid-template-columns: 55% 45%;
  background: #fff;
}

.login-brand {
  position: relative;
  display: grid;
  overflow: hidden;
  color: #fff;
  place-items: center;
  background:
    radial-gradient(circle at 20% 20%, rgba(255, 169, 77, 0.28), transparent 32%),
    linear-gradient(145deg, #172033 10%, #253452 100%);

  &::after {
    position: absolute;
    right: -160px;
    bottom: -180px;
    width: 520px;
    height: 520px;
    border: 1px solid rgba(255, 255, 255, 0.08);
    border-radius: 50%;
    content: '';
  }
}

.brand-content {
  position: relative;
  z-index: 1;
  max-width: 530px;

  h1 {
    margin: 28px 0 16px;
    font-size: 40px;
  }

  p {
    color: #bac4d6;
    font-size: 17px;
    line-height: 1.8;
  }
}

.brand-logo {
  display: grid;
  width: 66px;
  height: 66px;
  place-items: center;
  border-radius: 18px;
  background: linear-gradient(135deg, #ff9b54, #ff542e);
  box-shadow: 0 12px 32px rgba(255, 107, 53, 0.34);
  font-size: 30px;
  font-weight: 700;
}

.brand-points {
  display: flex;
  margin-top: 50px;
  gap: 30px;

  span {
    display: flex;
    align-items: center;
    color: #dce3ee;
    gap: 8px;
  }
}

.login-panel {
  display: grid;
  place-items: center;
  background: #f8f9fb;
}

.login-card {
  width: 420px;
  padding: 24px 28px;
  box-shadow: 0 22px 60px rgba(31, 45, 72, 0.09);

  h2 {
    margin: 0 0 8px;
    font-size: 28px;
  }

  > :deep(.el-card__body) > p {
    margin: 0 0 30px;
    color: #8892a3;
  }
}

.login-options {
  display: flex;
  justify-content: space-between;
  margin: -2px 0 22px;
}

.login-button {
  width: 100%;
}

.demo-tip {
  margin-top: 22px;
  padding: 10px;
  color: #9b6a50;
  border-radius: 7px;
  background: #fff5ef;
  text-align: center;
  font-size: 13px;
}
</style>
