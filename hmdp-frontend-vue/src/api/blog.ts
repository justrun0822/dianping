import { request } from './request'
import type { Blog, ScrollResult, UserInfo } from '@/types'

export const getHotBlogs = (current = 1) =>
  request<Blog[]>({ url: '/blog/hot', params: { current } })

export const getBlogDetail = (id: number) => request<Blog>({ url: `/blog/${id}` })

export const toggleBlogLike = (id: number) =>
  request<void>({ url: `/blog/like/${id}`, method: 'PUT' })

export const getBlogLikes = (id: number) =>
  request<UserInfo[]>({ url: `/blog/likes/${id}` })

export const getMyBlogs = (current = 1) =>
  request<Blog[]>({ url: '/blog/of/me', params: { current } })

export const getFollowBlogs = (lastId: number, offset = 0) =>
  request<ScrollResult<Blog>>({
    url: '/blog/of/follow',
    params: { lastId, offset },
  })
