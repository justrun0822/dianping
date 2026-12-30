import { request } from './request'
import type { Blog, BlogComment, BlogHotRankType, ScrollResult, UserInfo } from '@/types'

export const getHotBlogs = (current = 1) =>
  request<Blog[]>({ url: '/blog/hot', params: { current } })

export const getBlogHotRank = (type: BlogHotRankType = 'day', current = 1) =>
  request<Blog[]>({ url: '/blog/hot/rank', params: { type, current } })

export const getBlogDetail = (id: number) => request<Blog>({ url: `/blog/${id}` })

export const toggleBlogLike = (id: number) =>
  request<void>({ url: `/blog/like/${id}`, method: 'PUT' })

export const getBlogLikes = (id: number) =>
  request<UserInfo[]>({ url: `/blog/likes/${id}` })

export const getBlogComments = (blogId: number, current = 1) =>
  request<BlogComment[]>({ url: `/blog-comments/blog/${blogId}`, params: { current } })

export interface BlogCommentPayload {
  blogId: number
  content: string
  parentId?: number
  answerId?: number
}

export const createBlogComment = (payload: BlogCommentPayload) =>
  request<number>({ url: '/blog-comments', method: 'POST', data: payload })

export const getMyBlogs = (current = 1) =>
  request<Blog[]>({ url: '/blog/of/me', params: { current } })

export const getShopBlogs = (shopId: number, current = 1) =>
  request<Blog[]>({ url: `/blog/of/shop/${shopId}`, params: { current } })

export const getFollowBlogs = (lastId: number, offset = 0) =>
  request<ScrollResult<Blog>>({
    url: '/blog/of/follow',
    params: { lastId, offset },
  })

export interface BlogPublishPayload {
  title: string
  content: string
  images: string
  shopId: number
}

export const publishBlog = (payload: BlogPublishPayload) =>
  request<number>({ url: '/blog', method: 'POST', data: payload })
