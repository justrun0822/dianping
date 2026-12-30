<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAppStore } from '@/stores/app'
import { useUserStore } from '@/stores/user'

const appStore = useAppStore()
const userStore = useUserStore()
const router = useRouter()
const profileVisible = ref(false)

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
      <el-dropdown>
        <div class="admin-profile">
          <el-avatar :size="34">{{ userStore.userInfo?.name?.slice(0, 1) || '管' }}</el-avatar>
          <span>{{ userStore.userInfo?.name || '管理员' }}</span>
          <el-icon><ArrowDown /></el-icon>
        </div>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item @click="profileVisible = true">个人资料</el-dropdown-item>
            <el-dropdown-item divided @click="logout">退出登录</el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
    </div>

    <el-dialog v-model="profileVisible" title="当前管理员信息" width="460px">
      <el-descriptions v-if="userStore.userInfo" :column="1" border>
        <el-descriptions-item label="账号">{{ userStore.userInfo.username }}</el-descriptions-item>
        <el-descriptions-item label="姓名">{{ userStore.userInfo.name }}</el-descriptions-item>
        <el-descriptions-item label="所属角色">{{ userStore.userInfo.roles.join('、') }}</el-descriptions-item>
        <el-descriptions-item label="权限集合">{{ userStore.userInfo.permissions.join(', ') }}</el-descriptions-item>
      </el-descriptions>
    </el-dialog>
  </header>
</template>
