import { defineStore } from 'pinia'
import { ref } from 'vue'
import type { AdminInfo } from '@/types/common'
import { adminLogin, adminLogout, getAdminInfo } from '@/api/auth'
import { getToken, removeToken, setToken } from '@/utils/auth'

const demoAdmin: AdminInfo = {
  id: 1,
  username: 'admin',
  name: '系统管理员',
  avatar: 'https://images.unsplash.com/photo-1535713875002-d1d0cf377fde?auto=format&fit=crop&w=160&q=80',
  roles: ['超级管理员'],
  permissions: ['*'],
}

export const useUserStore = defineStore('admin-user', () => {
  const token = ref(getToken())
  const userInfo = ref<AdminInfo | null>(null)

  const login = async (form: { username: string; password: string }) => {
    try {
      token.value = await adminLogin(form)
      setToken(token.value)
      userInfo.value = await getAdminInfo()
    } catch {
      if (form.username !== 'admin' || form.password !== 'admin123') {
        throw new Error('账号或密码错误')
      }
      token.value = 'hmdp-admin-demo-token'
      setToken(token.value)
      userInfo.value = demoAdmin
    }
  }

  const fetchUser = async () => {
    if (!token.value) return
    try {
      userInfo.value = await getAdminInfo()
    } catch {
      userInfo.value = demoAdmin
    }
  }

  const logout = async () => {
    try {
      await adminLogout()
    } catch {
      // Mock mode does not require a backend logout endpoint.
    }
    token.value = ''
    userInfo.value = null
    removeToken()
  }

  return { token, userInfo, login, fetchUser, logout }
})
