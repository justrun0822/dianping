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
    // Fail-closed: empty permissions must never fall back to wildcard super-admin.
    permissionStore.permissions = Array.isArray(info.permissions) ? info.permissions : []
  }

  const clearLocalSession = () => {
    token.value = ''
    userInfo.value = null
    permissionStore.permissions = []
    removeToken()
  }

  const login = async (form: { username: string; password: string }) => {
    const issued = await adminLogin(form)
    token.value = issued
    setToken(issued)
    try {
      const info = await getAdminInfo()
      applyAdminInfo(info)
    } catch (error) {
      clearLocalSession()
      throw error
    }
  }

  const fetchUser = async () => {
    const current = getToken()
    token.value = current
    if (!current) return
    const info = await getAdminInfo()
    applyAdminInfo(info)
  }

  const logout = async () => {
    try {
      await adminLogout()
    } catch {
      // Clear local session even if backend logout fails.
    }
    clearLocalSession()
  }

  return { token, userInfo, login, fetchUser, logout, clearLocalSession }
})
