import { request } from './request'
import type { LoginForm, UserInfo, UserStats } from '@/types'

export const sendCode = (phone: string) =>
  request<void>({ url: '/user/code', method: 'POST', params: { phone } })

export const login = (data: LoginForm) =>
  request<string>({ url: '/user/login', method: 'POST', data })

export const getCurrentUser = () => request<UserInfo>({ url: '/user/me' })

export const getUserStats = () => request<UserStats>({ url: '/user/stats' })

export const getUserById = (id: number) => request<UserInfo>({ url: `/user/${id}` })

export const signToday = () => request<void>({ url: '/user/sign', method: 'POST' })

export const getSignCount = () => request<number>({ url: '/user/sign/count' })

export const getSignMonthDays = () => request<number[]>({ url: '/user/sign/month' })

export const logout = () => request<void>({ url: '/user/logout', method: 'POST' })
