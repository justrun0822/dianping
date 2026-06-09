import { request } from './request'
import type { PageQuery, PageResult } from '@/types/common'
import type { OrderItem } from '@/types/order'
export const getOrderPage = (params: PageQuery) => request<PageResult<OrderItem>>({ url: '/admin/order/page', params })
export const getOrder = (id: string) => request<OrderItem>({ url: `/admin/order/${id}` })
