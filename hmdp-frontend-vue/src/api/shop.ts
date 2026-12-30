import { request } from './request'
import type { Shop, ShopType } from '@/types'

export const getShopTypes = () => request<ShopType[]>({ url: '/shop-type/list' })

export const getShopsByType = (
  typeId: number,
  current = 1,
  x?: number,
  y?: number,
  distance?: number,
) =>
  request<Shop[]>({
    url: '/shop/of/type',
    params: { typeId, current, x, y, distance },
  })

export const searchShopsByName = (name?: string, current = 1) =>
  request<Shop[]>({
    url: '/shop/of/name',
    params: { name, current },
  })

export const getShopDetail = (id: number) =>
  request<Shop>({ url: `/shop/${id}` })
