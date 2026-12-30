import { createRouter, createWebHistory } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getToken } from '@/utils/auth'
import { usePermissionStore } from '@/stores/permission'
import { useUserStore } from '@/stores/user'
import AdminLayout from '@/layout/AdminLayout.vue'

export const ADMIN_CHILD_ROUTES = [
  { path: 'dashboard', component: () => import('@/views/Dashboard/Dashboard.vue'), meta: { title: '数据看板', permission: 'dashboard' } },
  { path: 'user', component: () => import('@/views/User/UserManage.vue'), meta: { title: '用户管理', permission: 'user' } },
  { path: 'shop', component: () => import('@/views/Shop/ShopManage.vue'), meta: { title: '商户列表', permission: 'shop:list' } },
  { path: 'shop/edit/:id?', component: () => import('@/views/Shop/ShopEdit.vue'), meta: { title: '编辑商户', permission: 'shop:list' } },
  { path: 'shop-type', component: () => import('@/views/Shop/ShopType.vue'), meta: { title: '商户分类', permission: 'shop:type' } },
  { path: 'voucher', component: () => import('@/views/Voucher/VoucherManage.vue'), meta: { title: '优惠券列表', permission: 'voucher' } },
  { path: 'seckill', component: () => import('@/views/Voucher/SeckillManage.vue'), meta: { title: '秒杀券管理', permission: 'voucher' } },
  { path: 'blog', component: () => import('@/views/Blog/BlogManage.vue'), meta: { title: '探店笔记', permission: 'blog' } },
  { path: 'order', component: () => import('@/views/Order/OrderManage.vue'), meta: { title: '订单管理', permission: 'order' } },
  { path: 'statistics', component: () => import('@/views/Statistics/Statistics.vue'), meta: { title: '数据统计', permission: 'statistics' } },
  { path: 'admin-user', component: () => import('@/views/System/AdminUser.vue'), meta: { title: '管理员管理', permission: 'system' } },
  { path: 'role', component: () => import('@/views/System/RoleManage.vue'), meta: { title: '角色管理', permission: 'system' } },
] as const

export function resolveFirstAllowedPath(can: (perm?: string) => boolean): string | null {
  for (const child of ADMIN_CHILD_ROUTES) {
    if (child.path.includes(':')) continue
    if (can(child.meta.permission)) {
      return `/${child.path}`
    }
  }
  return null
}

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', name: 'Login', component: () => import('@/views/Login/Login.vue'), meta: { title: '登录' } },
    {
      path: '/',
      component: AdminLayout,
      redirect: '/dashboard',
      children: [...ADMIN_CHILD_ROUTES],
    },
    { path: '/:pathMatch(.*)*', redirect: '/' },
  ],
})

router.beforeEach(async (to) => {
  document.title = `${to.meta.title || '管理后台'} - 黑马点评`
  const token = getToken()
  const userStore = useUserStore()
  const permissionStore = usePermissionStore()

  if (to.path === '/login') {
    if (!token) return true
    if (!userStore.userInfo) {
      try {
        await userStore.fetchUser()
      } catch {
        userStore.clearLocalSession()
        return true
      }
    }
    const landing = resolveFirstAllowedPath((p) => permissionStore.can(p))
    if (landing) return landing
    userStore.clearLocalSession()
    return true
  }

  if (!token) return `/login?redirect=${encodeURIComponent(to.fullPath)}`

  if (!userStore.userInfo) {
    try {
      await userStore.fetchUser()
    } catch {
      // Clear local session before redirecting to /login to prevent infinite redirect loops.
      userStore.clearLocalSession()
      return `/login?redirect=${encodeURIComponent(to.fullPath)}`
    }
  }

  const requiredPermission = to.meta.permission as string | undefined
  if (requiredPermission && !permissionStore.can(requiredPermission)) {
    const fallback = resolveFirstAllowedPath((p) => permissionStore.can(p))
    if (!fallback) {
      ElMessage.error('当前账号未分配任何页面权限，请联系超级管理员')
      await userStore.logout()
      return '/login'
    }
    if (to.path !== '/dashboard') {
      ElMessage.warning('当前角色没有访问该页面的权限')
    }
    return to.path === fallback ? false : fallback
  }
  return true
})

export default router
