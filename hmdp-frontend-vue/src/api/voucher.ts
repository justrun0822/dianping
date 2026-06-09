import { request } from './request'
import type { Voucher } from '@/types'

export const getShopVouchers = (shopId: number) =>
  request<Voucher[]>({ url: `/voucher/list/${shopId}` })

export const seckillVoucher = (id: number) =>
  request<number>({ url: `/voucher-order/seckill/${id}`, method: 'POST' })
