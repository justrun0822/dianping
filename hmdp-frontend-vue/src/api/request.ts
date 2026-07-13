import axios, { type AxiosRequestConfig } from 'axios'
import { showFailToast } from 'vant'
import { ApiError, type ApiResponse } from '@/types'
import { getToken, removeToken } from '@/utils/auth'

const client = axios.create({
  baseURL: '/api',
  timeout: 10000,
})

client.interceptors.request.use((config) => {
  const token = getToken()
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

client.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error.response?.status === 401) {
      removeToken()
      if (window.location.pathname !== '/login') {
        const fullPath = `${window.location.pathname}${window.location.search}${window.location.hash}`
        window.location.href = `/login?redirect=${encodeURIComponent(fullPath)}`
      }
    }
    return Promise.reject(error)
  },
)

export async function request<T>(config: AxiosRequestConfig): Promise<T> {
  try {
    const response = await client.request<ApiResponse<T>>(config)
    if (!response.data.success) {
      throw new ApiError(
        response.data.errorMsg || '请求失败',
        response.status,
        response.data.errorCode,
        response.data.requestId,
      )
    }
    return response.data.data
  } catch (error) {
    if (axios.isAxiosError(error) && !error.response) throw error

    const response = axios.isAxiosError<ApiResponse<unknown>>(error) ? error.response : undefined
    const message = response?.data?.errorMsg
      || (response?.status === 403 ? '没有权限执行此操作' : undefined)
      || (response?.status === 429 ? '请求过于频繁，请稍后重试' : undefined)
      || (error instanceof Error ? error.message : '网络异常，请稍后重试')
    showFailToast(message)

    if (response) {
      throw new ApiError(message, response.status, response.data.errorCode, response.data.requestId)
    }
    throw error
  }
}

export default client
