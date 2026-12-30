import { defineStore } from 'pinia'
import { ref } from 'vue'
import type { AdminInfo } from '@/types/common'
import { adminLogin, adminLogout, getAdminInfo } from '@/api/auth'
import { usePermissionStore } from '@/stores/permission'
import { getToken, removeToken, setToken } from '@/utils/auth'

export const useUserStore = defineStore('admin-user', () => {
  const token = ref(getToken())
  const userInfo = ref<AdminInfo | null>(null)
  const permissionStore = usePermissionStore()

  const applyAdminInfo = (info: AdminInfo) => {
    userInfo.value = info
    permissionStore.permissions = info.permissions?.length ? info.permissions : ['*']
  }

  const login = async (form: { username: string; password: string }) => {
    const issued = await adminLogin(form)
    token.value = issued
    setToken(issued)
    const info = await getAdminInfo()
    applyAdminInfo(info)
  }

  const fetchUser = async () => {
    if (!token.value) return
    const info = await getAdminInfo()
    applyAdminInfo(info)
  }

  const logout = async () => {
    try {
      await adminLogout()
    } catch {
      // Clear local session even if backend logout fails.
    }
    token.value = ''
    userInfo.value = null
    permissionStore.permissions = []
    removeToken()
  }

  return { token, userInfo, login, fetchUser, logout }
})
