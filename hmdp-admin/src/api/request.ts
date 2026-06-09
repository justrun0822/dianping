import axios, { type AxiosRequestConfig } from 'axios'
import { ElMessage } from 'element-plus'
import type { ApiResponse } from '@/types/common'
import { getToken, removeToken } from '@/utils/auth'

const client = axios.create({ baseURL: '/api', timeout: 10000 })

client.interceptors.request.use((config) => {
  const token = getToken()
  if (token) config.headers.authorization = token
  return config
})

client.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error.response?.status
    if (status === 401) {
      removeToken()
      if (location.pathname !== '/login') location.href = '/login'
    } else if (status === 403) {
      ElMessage.error('无权限执行该操作')
    }
    return Promise.reject(error)
  },
)

export async function request<T>(config: AxiosRequestConfig): Promise<T> {
  const response = await client.request<ApiResponse<T>>(config)
  if (!response.data.success) throw new Error(response.data.errorMsg || '请求失败')
  return response.data.data
}
