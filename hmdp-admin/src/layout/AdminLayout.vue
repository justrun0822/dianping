<script setup lang="ts">
import { onMounted } from 'vue'
import { useAppStore } from '@/stores/app'
import { useUserStore } from '@/stores/user'

const appStore = useAppStore()
const userStore = useUserStore()

onMounted(() => {
  if (!userStore.userInfo && userStore.token) {
    userStore.fetchUser().catch(() => {})
  }
})
</script>

<template>
  <div class="admin-shell">
    <AppSidebar />
    <div class="admin-main" :class="{ expanded: appStore.collapsed }">
      <AppHeader />
      <main class="page-container">
        <router-view v-slot="{ Component }">
          <transition name="fade" mode="out-in">
            <component :is="Component" />
          </transition>
        </router-view>
      </main>
    </div>
  </div>
</template>
