import { request } from './request'

export interface OverviewStats {
  users: number
  todayUsers: number
  shops: number
  monthShops: number
  orders: number
  todayOrders: number
  sales: number
  todaySales: number
  todayUv: number
}

export interface UserTrendPoint {
  date: string
  fullDate: string
  count: number
}

export interface OrderTrendPoint {
  date: string
  fullDate: string
  orders: number
  sales: number
}

export interface NameValueStat {
  name: string
  value: number
}

export const getOverview = () =>
  request<OverviewStats>({ url: '/admin/statistics/overview' })

export const getUserTrend = (days = 7) =>
  request<UserTrendPoint[]>({ url: '/admin/statistics/user-trend', params: { days } })

export const getOrderTrend = (days = 7) =>
  request<OrderTrendPoint[]>({ url: '/admin/statistics/order-trend', params: { days } })

export const getShopTypeStats = () =>
  request<NameValueStat[]>({ url: '/admin/statistics/shop-type' })

export const getVoucherFunnel = () =>
  request<NameValueStat[]>({ url: '/admin/statistics/voucher-funnel' })
