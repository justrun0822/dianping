import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import * as userApi from '@/api/user'
import type { LoginForm, UserInfo } from '@/types'
import { getToken, removeToken, setToken } from '@/utils/auth'

export const useUserStore = defineStore('user', () => {
  const token = ref(getToken())
  const user = ref<UserInfo | null>(null)
  const isLoggedIn = computed(() => Boolean(token.value || getToken()))

  const login = async (form: LoginForm) => {
    const value = await userApi.login(form)
    token.value = value
    setToken(value)
    try {
      await fetchUser()
    } catch (error) {
      token.value = ''
      user.value = null
      removeToken()
      throw error
    }
  }

  const fetchUser = async () => {
    const current = getToken()
    token.value = current
    if (!current) return null
    user.value = await userApi.getCurrentUser()
    return user.value
  }

  const logout = async () => {
    try {
      await userApi.logout()
    } catch {
      // 后端不可用时仍清理本地登录态。
    }
    token.value = ''
    user.value = null
    removeToken()
  }

  return { token, user, isLoggedIn, login, fetchUser, logout }
})
