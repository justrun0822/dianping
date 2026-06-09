import { request } from './request'
import type { ShopTypeItem } from '@/types/shop'
export const getShopTypeList = () => request<ShopTypeItem[]>({ url: '/admin/shop-type/list' })
export const saveShopType = (data: Partial<ShopTypeItem>) => request<void>({ url: '/admin/shop-type', method: data.id ? 'PUT' : 'POST', data })
export const deleteShopType = (id: number) => request<void>({ url: `/admin/shop-type/${id}`, method: 'DELETE' })
