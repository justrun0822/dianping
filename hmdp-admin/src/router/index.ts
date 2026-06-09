import { createRouter, createWebHistory } from 'vue-router'
import { getToken } from '@/utils/auth'
import AdminLayout from '@/layout/AdminLayout.vue'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', name: 'Login', component: () => import('@/views/Login/Login.vue'), meta: { title: '登录' } },
    {
      path: '/',
      component: AdminLayout,
      redirect: '/dashboard',
      children: [
        { path: 'dashboard', component: () => import('@/views/Dashboard/Dashboard.vue'), meta: { title: '数据看板' } },
        { path: 'user', component: () => import('@/views/User/UserManage.vue'), meta: { title: '用户管理' } },
        { path: 'shop', component: () => import('@/views/Shop/ShopManage.vue'), meta: { title: '商户列表' } },
        { path: 'shop/edit/:id?', component: () => import('@/views/Shop/ShopEdit.vue'), meta: { title: '编辑商户' } },
        { path: 'shop-type', component: () => import('@/views/Shop/ShopType.vue'), meta: { title: '商户分类' } },
        { path: 'voucher', component: () => import('@/views/Voucher/VoucherManage.vue'), meta: { title: '优惠券列表' } },
        { path: 'seckill', component: () => import('@/views/Voucher/SeckillManage.vue'), meta: { title: '秒杀券管理' } },
        { path: 'blog', component: () => import('@/views/Blog/BlogManage.vue'), meta: { title: '探店笔记' } },
        { path: 'order', component: () => import('@/views/Order/OrderManage.vue'), meta: { title: '订单管理' } },
        { path: 'statistics', component: () => import('@/views/Statistics/Statistics.vue'), meta: { title: '数据统计' } },
        { path: 'admin-user', component: () => import('@/views/System/AdminUser.vue'), meta: { title: '管理员管理' } },
        { path: 'role', component: () => import('@/views/System/RoleManage.vue'), meta: { title: '角色管理' } },
      ],
    },
    { path: '/:pathMatch(.*)*', redirect: '/dashboard' },
  ],
})

router.beforeEach((to) => {
  document.title = `${to.meta.title || '管理后台'} - 黑马点评`
  if (to.path === '/login') return getToken() ? '/dashboard' : true
  return getToken() ? true : `/login?redirect=${encodeURIComponent(to.fullPath)}`
})

export default router
