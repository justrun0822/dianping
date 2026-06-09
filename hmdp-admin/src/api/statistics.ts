import { request } from './request'
export const getOverview = () => request<Record<string, number>>({ url: '/admin/statistics/overview' })
export const getUserTrend = () => request<unknown[]>({ url: '/admin/statistics/user-trend' })
export const getOrderTrend = () => request<unknown[]>({ url: '/admin/statistics/order-trend' })
export const getShopTypeStats = () => request<unknown[]>({ url: '/admin/statistics/shop-type' })
