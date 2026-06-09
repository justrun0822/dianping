import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import * as userApi from '@/api/user'
import type { LoginForm, UserInfo } from '@/types'
import { getToken, removeToken, setToken } from '@/utils/auth'

export const useUserStore = defineStore('user', () => {
  const token = ref(getToken())
  const user = ref<UserInfo | null>(null)
  const isLoggedIn = computed(() => Boolean(token.value))

  const login = async (form: LoginForm) => {
    const value = await userApi.login(form)
    token.value = value
    setToken(value)
    await fetchUser()
  }

  const fetchUser = async () => {
    if (!token.value) return null
    user.value = await userApi.getCurrentUser()
    return user.value
  }

  const loginAsDemo = (demoUser: UserInfo) => {
    const demoToken = 'mock-demo-token'
    token.value = demoToken
    user.value = demoUser
    setToken(demoToken)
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

  return { token, user, isLoggedIn, login, loginAsDemo, fetchUser, logout }
})
