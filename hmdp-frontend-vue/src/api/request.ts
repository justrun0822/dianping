import axios, { type AxiosRequestConfig } from 'axios'
import { showFailToast } from 'vant'
import type { ApiResponse } from '@/types'
import { getToken, removeToken } from '@/utils/auth'

const client = axios.create({
  baseURL: '/api',
  timeout: 10000,
})

client.interceptors.request.use((config) => {
  const token = getToken()
  if (token) {
    config.headers.authorization = token
  }
  return config
})

client.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error.response?.status
    if (status === 401) {
      removeToken()
      if (window.location.pathname !== '/login') {
        window.location.href = `/login?redirect=${encodeURIComponent(window.location.pathname)}`
      }
    }
    return Promise.reject(error)
  },
)

export async function request<T>(config: AxiosRequestConfig): Promise<T> {
  try {
    const response = await client.request<ApiResponse<T>>(config)
    if (!response.data.success) {
      throw new Error(response.data.errorMsg || '请求失败')
    }
    return response.data.data
  } catch (error) {
    if (axios.isAxiosError(error) && !error.response) {
      throw error
    }
    const message = error instanceof Error ? error.message : '网络异常，请稍后重试'
    showFailToast(message)
    throw error
  }
}

export default client
