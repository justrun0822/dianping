<script setup lang="ts">
import { useRouter } from 'vue-router'
import { useAppStore } from '@/stores/app'
import { useUserStore } from '@/stores/user'

const appStore = useAppStore()
const userStore = useUserStore()
const router = useRouter()

async function logout() {
  await userStore.logout()
  router.replace('/login')
}
</script>

<template>
  <header class="app-header">
    <div class="header-left">
      <el-icon class="collapse-trigger" @click="appStore.toggleSidebar">
        <component :is="appStore.collapsed ? 'Expand' : 'Fold'" />
      </el-icon>
      <AppBreadcrumb />
    </div>
    <div class="header-right">
      <el-tooltip content="消息通知">
        <el-badge :value="3" class="header-badge"><el-icon><Bell /></el-icon></el-badge>
      </el-tooltip>
      <el-dropdown>
        <div class="admin-profile">
          <el-avatar :size="34">{{ userStore.userInfo?.name?.slice(0, 1) || '管' }}</el-avatar>
          <span>{{ userStore.userInfo?.name || '管理员' }}</span>
          <el-icon><ArrowDown /></el-icon>
        </div>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item>个人资料</el-dropdown-item>
            <el-dropdown-item divided @click="logout">退出登录</el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
    </div>
  </header>
</template>
