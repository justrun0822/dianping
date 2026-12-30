import { request } from './request'
import type { PageQuery, PageResult } from '@/types/common'
import type { UserItem } from '@/types/user'

export const getUserPage = (params: PageQuery) =>
  request<PageResult<UserItem>>({ url: '/admin/user/page', params })

export const getUserDetail = (id: number) =>
  request<UserItem>({ url: `/admin/user/${id}` })

export const updateUserStatus = (id: number, status: number | string) =>
  request<void>({ url: `/admin/user/${id}/status`, method: 'PUT', data: { status: Number(status) } })

export const deleteUser = (id: number) =>
  request<void>({ url: `/admin/user/${id}`, method: 'DELETE' })
