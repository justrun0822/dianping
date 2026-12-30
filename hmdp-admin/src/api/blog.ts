import { request } from './request'
import type { PageQuery, PageResult } from '@/types/common'
import type { BlogItem } from '@/types/blog'

export const getBlogPage = (params: PageQuery) =>
  request<PageResult<BlogItem>>({ url: '/admin/blog/page', params })

export const updateBlogStatus = (id: number, status: number | string) =>
  request<void>({ url: `/admin/blog/${id}/status`, method: 'PUT', data: { status: Number(status) } })

export const deleteBlog = (id: number) =>
  request<void>({ url: `/admin/blog/${id}`, method: 'DELETE' })
