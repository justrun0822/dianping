import axios, { type AxiosRequestConfig, type InternalAxiosRequestConfig } from 'axios'
import { showFailToast } from 'vant'
import { ApiError, type ApiResponse } from '@/types'
import { getToken, removeToken, setToken } from '@/utils/auth'

type RetryableRequestConfig = InternalAxiosRequestConfig & { _authRetried?: boolean }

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
  timeout: 10000,
  withCredentials: true,
})

const redirectToLogin = () => {
  if (window.location.pathname === '/login') return
  const fullPath = `${window.location.pathname}${window.location.search}${window.location.hash}`
  window.location.href = `/login?redirect=${encodeURIComponent(fullPath)}`
}

const refreshAccessToken = createSingleFlight(() => axios
  .post<ApiResponse<string>>('/api/user/refresh', undefined, { withCredentials: true })
  .then((response) => {
    if (!response.data.success || !response.data.data) {
      throw new ApiError(
        response.data.errorMsg || '登录状态已失效',
        response.status,
        response.data.errorCode,
        response.data.requestId,
      )
    }
    setToken(response.data.data)
    return response.data.data
  }))

client.interceptors.request.use((config) => {
  const token = getToken()
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

client.interceptors.response.use(
  (response) => response,
  async (error) => {
    const config = error.config as RetryableRequestConfig | undefined
    const errorCode = error.response?.data?.errorCode
    const isLogoutRequest = Boolean(config?.url?.includes('/user/logout'))
    if (
      error.response?.status === 401
      && errorCode === 'ACCESS_TOKEN_EXPIRED'
      && config
      && !config._authRetried
      && !config.url?.includes('/user/refresh')
      && !isLogoutRequest
    ) {
      config._authRetried = true
      try {
        // A slower 401 may arrive after another request has already refreshed the token.
        // Reuse that newer token instead of rotating the refresh cookie a second time.
        const currentToken = getToken()
        const token = hasNewerAccessToken(config.headers.Authorization, currentToken)
          ? currentToken!
          : await refreshAccessToken()
        config.headers.Authorization = `Bearer ${token}`
        return client.request(config)
      } catch (refreshError) {
        removeToken()
        redirectToLogin()
        return Promise.reject(refreshError)
      }
    }
    if (error.response?.status === 401 && !isLogoutRequest) {
      removeToken()
      redirectToLogin()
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
