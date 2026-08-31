<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'

const route = useRoute()
const router = useRouter()

const tabs = [
  { path: '/', name: '首页', icon: 'wap-home-o' },
  { path: '/nearby', name: '附近', icon: 'location-o' },
  { path: '/blogs', name: '探店', icon: 'notes-o' },
  { path: '/follow', name: '关注', icon: 'friends-o' },
  { path: '/profile', name: '我的', icon: 'user-o' },
]

const active = computed(() => {
  const index = tabs.findIndex((tab) =>
    tab.path === '/' ? route.path === '/' : route.path.startsWith(tab.path),
  )
  return Math.max(index, 0)
})

const changeTab = (index: number) => {
  const tab = tabs[index]
  if (!tab) return
  router.push(tab.path)
}
</script>

<template>
  <van-tabbar
    :model-value="active"
    fixed
    placeholder
    safe-area-inset-bottom
    active-color="#ff5a36"
    inactive-color="#999"
    @change="changeTab"
  >
    <van-tabbar-item v-for="tab in tabs" :key="tab.path" :icon="tab.icon">
      {{ tab.name }}
    </van-tabbar-item>
  </van-tabbar>
</template>

<style scoped>
.van-tabbar {
  left: 50%;
  width: min(100%, 414px);
  transform: translateX(-50%);
  border-top: 1px solid #f2f2f2;
  box-shadow: 0 -6px 20px rgb(0 0 0 / 5%);
}
</style>
