<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { useAppStore } from '@/stores/app'
import { usePermissionStore } from '@/stores/permission'

interface MenuItem {
  path?: string
  title: string
  icon?: string
  permission?: string
  children?: MenuItem[]
}

const route = useRoute()
const appStore = useAppStore()
const permissionStore = usePermissionStore()

const rawMenus: MenuItem[] = [
  { path: '/dashboard', title: '数据看板', icon: 'DataAnalysis', permission: 'dashboard' },
  { path: '/user', title: '用户管理', icon: 'User', permission: 'user' },
  {
    title: '商户管理',
    icon: 'Shop',
    children: [
      { path: '/shop', title: '商户列表', permission: 'shop:list' },
      { path: '/shop-type', title: '商户分类', permission: 'shop:type' },
    ],
  },
  {
    title: '优惠券管理',
    icon: 'Ticket',
    children: [
      { path: '/voucher', title: '优惠券列表', permission: 'voucher' },
      { path: '/seckill', title: '秒杀券管理', permission: 'voucher' },
    ],
  },
  { path: '/blog', title: '探店笔记', icon: 'Document', permission: 'blog' },
  { path: '/order', title: '订单管理', icon: 'List', permission: 'order' },
  { path: '/statistics', title: '数据统计', icon: 'TrendCharts', permission: 'statistics' },
  {
    title: '系统管理',
    icon: 'Setting',
    children: [
      { path: '/admin-user', title: '管理员管理', permission: 'system' },
      { path: '/role', title: '角色管理', permission: 'system' },
    ],
  },
]

const visibleMenus = computed(() =>
  rawMenus
    .map((menu) => {
      if (menu.children) {
        const children = menu.children.filter((child) => permissionStore.can(child.permission))
        return children.length ? { ...menu, children } : null
      }
      return permissionStore.can(menu.permission) ? menu : null
    })
    .filter((item): item is MenuItem => item !== null),
)
</script>

<template>
  <aside class="app-sidebar" :class="{ collapsed: appStore.collapsed }">
    <div class="admin-logo">
      <div class="logo-mark">黑</div>
      <strong v-show="!appStore.collapsed">黑马点评管理端</strong>
    </div>
    <el-scrollbar>
      <el-menu
        :default-active="route.path"
        :collapse="appStore.collapsed"
        router
        background-color="#172033"
        text-color="#aeb8ca"
        active-text-color="#ff7a45"
      >
        <template v-for="menu in visibleMenus" :key="menu.title">
          <el-sub-menu v-if="menu.children" :index="menu.title">
            <template #title>
              <el-icon><component :is="menu.icon" /></el-icon>
              <span>{{ menu.title }}</span>
            </template>
            <el-menu-item v-for="child in menu.children" :key="child.path" :index="child.path">
              {{ child.title }}
            </el-menu-item>
          </el-sub-menu>
          <el-menu-item v-else :index="menu.path">
            <el-icon><component :is="menu.icon" /></el-icon>
            <template #title>{{ menu.title }}</template>
          </el-menu-item>
        </template>
      </el-menu>
    </el-scrollbar>
  </aside>
</template>
