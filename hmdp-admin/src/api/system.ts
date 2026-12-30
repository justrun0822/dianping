import { request } from './request'
import type { AdminUserItem, RoleItem } from '@/types/user'

export const getAdminUsers = () =>
  request<AdminUserItem[]>({ url: '/admin/system/admins' })

export const saveAdminUser = (data: Partial<AdminUserItem> & { password?: string }) =>
  request<number | void>({ url: '/admin/system/admins', method: data.id ? 'PUT' : 'POST', data })

export const resetAdminPassword = (id: number, newPassword: string) =>
  request<void>({
    url: `/admin/system/admins/${id}/reset-password`,
    method: 'PUT',
    data: { newPassword },
  })

export const deleteAdminUser = (id: number) =>
  request<void>({ url: `/admin/system/admins/${id}`, method: 'DELETE' })

export const getRoles = () =>
  request<RoleItem[]>({ url: '/admin/system/roles' })

export const saveRole = (data: Partial<RoleItem>) =>
  request<number | void>({ url: '/admin/system/roles', method: data.id ? 'PUT' : 'POST', data })

export const deleteRole = (id: number) =>
  request<void>({ url: `/admin/system/roles/${id}`, method: 'DELETE' })
