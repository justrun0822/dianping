import { request } from './request'
import type { PageQuery, PageResult } from '@/types/common'
import type { ShopItem } from '@/types/shop'

export const getShopPage = (params: PageQuery) =>
  request<PageResult<ShopItem>>({ url: '/admin/shop/page', params })

export const getShop = (id: number) =>
  request<ShopItem>({ url: `/admin/shop/${id}` })

export const saveShop = (data: Partial<ShopItem>) =>
  request<number | void>({ url: '/admin/shop', method: data.id ? 'PUT' : 'POST', data })

export const deleteShop = (id: number) =>
  request<void>({ url: `/admin/shop/${id}`, method: 'DELETE' })

export const updateShopStatus = (id: number, status: number | string) =>
  request<void>({ url: `/admin/shop/${id}/status`, method: 'PUT', data: { status: Number(status) } })
