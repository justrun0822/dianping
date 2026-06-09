import { request } from './request'
import type { AdminInfo } from '@/types/common'

export const adminLogin = (data: { username: string; password: string }) =>
  request<string>({ url: '/admin/login', method: 'POST', data })
export const getAdminInfo = () => request<AdminInfo>({ url: '/admin/me' })
export const adminLogout = () => request<void>({ url: '/admin/logout', method: 'POST' })
