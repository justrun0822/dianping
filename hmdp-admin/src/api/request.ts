import axios, { type AxiosRequestConfig, type InternalAxiosRequestConfig } from 'axios'
import { ElMessage } from 'element-plus'
import type { ApiResponse } from '@/types/common'
import { getToken, removeToken, setToken } from '@/utils/auth'

type RetryableConfig = InternalAxiosRequestConfig & { _authRetried?: boolean }

export const createSingleFlight = <T>(factory: () => Promise<T>) => {
  let running: Promise<T> | null = null
  return () => {
    if (!running) {
      running = factory().finally(() => {
        running = null
      })
    }
    return running
  }
}

export const hasNewerAccessToken = (
  requestAuthorization: unknown,
  currentToken: string | null,
) => Boolean(
  currentToken
  && String(requestAuthorization || '') !== `Bearer ${currentToken}`,
)

const client = axios.create({
  baseURL: '/api',
  timeout: 15000,
  withCredentials: true,
})

const redirectToLogin = () => {
  if (location.pathname !== '/login') {
    location.href = `/login?redirect=${encodeURIComponent(location.pathname + location.search)}`
  }
}

const refreshAdminToken = createSingleFlight(() => axios
  .post<ApiResponse<string>>('/api/admin/refresh', undefined, { withCredentials: true })
  .then((response) => {
    if (!response.data.success || !response.data.data) {
      throw new Error(response.data.errorMsg || '登录状态已失效')
    }
    setToken(response.data.data)
    return response.data.data
  }))

client.interceptors.request.use((config) => {
  const token = getToken()
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

client.interceptors.response.use(
  (response) => response,
  async (error) => {
    const config = error.config as RetryableConfig | undefined
    const status = error.response?.status
    const errorCode = error.response?.data?.errorCode
    const message = error.response?.data?.errorMsg
    const isLogoutRequest = Boolean(config?.url?.includes('/admin/logout'))

    if (
      status === 401
      && errorCode === 'ACCESS_TOKEN_EXPIRED'
      && config
      && !config._authRetried
      && !config.url?.includes('/admin/refresh')
      && !config.url?.includes('/admin/login')
      && !isLogoutRequest
    ) {
      config._authRetried = true
      try {
        const currentToken = getToken()
        const nextToken = hasNewerAccessToken(config.headers.Authorization, currentToken)
          ? currentToken!
          : await refreshAdminToken()
        config.headers.Authorization = `Bearer ${nextToken}`
        return client.request(config)
      } catch (refreshError) {
        removeToken()
        redirectToLogin()
        return Promise.reject(refreshError)
      }
    }

    if (status === 401 && !isLogoutRequest) {
      removeToken()
      redirectToLogin()
    } else if (status === 403) {
      ElMessage.error(message || '无权限执行该操作')
    } else if (status === 429) {
      ElMessage.error(message || '请求过于频繁，请稍后再试')
    } else if (message) {
      ElMessage.error(message)
    } else {
      ElMessage.error(error?.message || '网络请求失败，请检查后端服务')
    }
    return Promise.reject(error)
  },
)

export async function request<T>(config: AxiosRequestConfig): Promise<T> {
  const response = await client.request<ApiResponse<T>>(config)
  if (!response.data.success) {
    const msg = response.data.errorMsg || '请求失败'
    ElMessage.error(msg)
    throw new Error(msg)
  }
  return response.data.data
}
