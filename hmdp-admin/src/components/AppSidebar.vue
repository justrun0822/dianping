<script setup lang="ts">
import { useRoute } from 'vue-router'
import { useAppStore } from '@/stores/app'

const route = useRoute()
const appStore = useAppStore()

const menus = [
  { path: '/dashboard', title: '数据看板', icon: 'DataAnalysis' },
  { path: '/user', title: '用户管理', icon: 'User' },
  {
    title: '商户管理',
    icon: 'Shop',
    children: [
      { path: '/shop', title: '商户列表' },
      { path: '/shop-type', title: '商户分类' },
    ],
  },
  {
    title: '优惠券管理',
    icon: 'Ticket',
    children: [
      { path: '/voucher', title: '优惠券列表' },
      { path: '/seckill', title: '秒杀券管理' },
    ],
  },
  { path: '/blog', title: '探店笔记', icon: 'Document' },
  { path: '/order', title: '订单管理', icon: 'List' },
  { path: '/statistics', title: '数据统计', icon: 'TrendCharts' },
  {
    title: '系统管理',
    icon: 'Setting',
    children: [
      { path: '/admin-user', title: '管理员管理' },
      { path: '/role', title: '角色管理' },
    ],
  },
]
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
        <template v-for="menu in menus" :key="menu.title">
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
