import { request } from './request'
import type { Shop, ShopType } from '@/types'

export const getShopTypes = () => request<ShopType[]>({ url: '/shop-type/list' })

export const getShopsByType = (
  typeId: number,
  current = 1,
  x?: number,
  y?: number,
) =>
  request<Shop[]>({
    url: '/shop/of/type',
    params: { typeId, current, x, y },
  })

export const getShopDetail = (id: number) =>
  request<Shop>({ url: `/shop/${id}` })
