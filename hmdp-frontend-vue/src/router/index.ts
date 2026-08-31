import { createRouter, createWebHistory } from 'vue-router'
import { hasToken } from '@/utils/auth'

const routes = [
  { path: '/', name: 'home', component: () => import('@/views/Home/Home.vue') },
  { path: '/login', name: 'login', component: () => import('@/views/Login/Login.vue') },
  { path: '/shops', name: 'shops', component: () => import('@/views/Shop/ShopList.vue') },
  { path: '/shop/:id', name: 'shop-detail', component: () => import('@/views/Shop/ShopDetail.vue') },
  { path: '/vouchers/:shopId?', name: 'vouchers', component: () => import('@/views/Voucher/VoucherSeckill.vue') },
  { path: '/blogs', name: 'blogs', component: () => import('@/views/Blog/BlogList.vue') },
  { path: '/blog/publish', name: 'blog-publish', component: () => import('@/views/Blog/BlogPublish.vue'), meta: { requiresAuth: true } },
  { path: '/blog/:id', name: 'blog-detail', component: () => import('@/views/Blog/BlogDetail.vue') },
  { path: '/follow', name: 'follow', component: () => import('@/views/Follow/Follow.vue'), meta: { requiresAuth: true } },
  { path: '/nearby', name: 'nearby', component: () => import('@/views/Nearby/Nearby.vue') },
  { path: '/sign', name: 'sign', component: () => import('@/views/Sign/Sign.vue'), meta: { requiresAuth: true } },
  { path: '/profile', name: 'profile', component: () => import('@/views/User/Profile.vue'), meta: { requiresAuth: true } },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior: () => ({ top: 0 }),
})

router.beforeEach((to) => {
  if (to.meta.requiresAuth && !hasToken()) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (to.path === '/login' && hasToken()) return '/'
  return true
})

export default router
