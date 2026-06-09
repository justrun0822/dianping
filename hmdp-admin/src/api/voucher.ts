import { request } from './request'
import type { PageQuery, PageResult } from '@/types/common'
import type { SeckillItem, VoucherItem } from '@/types/voucher'
export const getVoucherPage = (params: PageQuery) => request<PageResult<VoucherItem>>({ url: '/admin/voucher/page', params })
export const saveVoucher = (data: Partial<VoucherItem>) => request<void>({ url: '/admin/voucher', method: data.id ? 'PUT' : 'POST', data })
export const deleteVoucher = (id: number) => request<void>({ url: `/admin/voucher/${id}`, method: 'DELETE' })
export const getSeckillPage = (params: PageQuery) => request<PageResult<SeckillItem>>({ url: '/admin/seckill/page', params })
