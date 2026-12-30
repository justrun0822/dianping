import { request } from './request'
import type { UserInfo } from '@/types'

export const toggleFollow = (id: number, isFollow: boolean) =>
  request<void>({ url: `/follow/${id}/${isFollow}`, method: 'PUT' })

export const getFollowStatus = (id: number) =>
  request<boolean>({ url: `/follow/or/not/${id}` })

export const getCommonFollows = (id: number) =>
  request<UserInfo[]>({ url: `/follow/common/${id}` })

export const getMyFollows = () =>
  request<UserInfo[]>({ url: '/follow/list' })
