import { request } from './request'
import type { PageQuery, PageResult } from '@/types/common'
import type { SeckillItem, VoucherItem } from '@/types/voucher'

export const getVoucherPage = (params: PageQuery) =>
  request<PageResult<VoucherItem>>({ url: '/admin/voucher/page', params })

export const saveVoucher = (data: Partial<VoucherItem> & { stock?: number; beginTime?: string; endTime?: string }) =>
  request<number | void>({ url: '/admin/voucher', method: data.id ? 'PUT' : 'POST', data })

export const updateVoucherStatus = (id: number, status: number) =>
  request<void>({ url: `/admin/voucher/${id}/status`, method: 'PUT', data: { status } })

export const deleteVoucher = (id: number) =>
  request<void>({ url: `/admin/voucher/${id}`, method: 'DELETE' })

export const getSeckillPage = (params: PageQuery) =>
  request<PageResult<SeckillItem>>({ url: '/admin/seckill/page', params })

export const saveSeckill = (data: Partial<SeckillItem>) =>
  request<number | void>({ url: '/admin/seckill', method: data.voucherId ? 'PUT' : 'POST', data })

export const closeSeckill = (voucherId: number) =>
  request<void>({ url: `/admin/seckill/${voucherId}/close`, method: 'PUT' })
