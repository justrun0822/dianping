import { request } from './request'
import type { Voucher, VoucherOrderStatus } from '@/types'

export const getShopVouchers = (shopId: number) =>
  request<Voucher[]>({ url: `/voucher/list/${shopId}` })

export const seckillVoucher = (id: number) =>
  request<string | number>({ url: `/voucher-order/seckill/${id}`, method: 'POST' })
    .then((orderId) => String(orderId))

export const getVoucherOrderStatus = (orderId: string) =>
  request<VoucherOrderStatus>({ url: `/voucher-order/${orderId}/status` })

export async function pollVoucherOrderStatus(
  orderId: string,
  options: { maxAttempts?: number; intervalMs?: number } = {},
): Promise<VoucherOrderStatus> {
  const maxAttempts = options.maxAttempts ?? 15
  const intervalMs = options.intervalMs ?? 400
  let latest: VoucherOrderStatus = { orderId, status: 'PENDING' }
  for (let attempt = 0; attempt < maxAttempts; attempt++) {
    latest = await getVoucherOrderStatus(orderId)
    if (latest.status === 'SUCCEEDED' || latest.status === 'FAILED') {
      return latest
    }
    if (attempt < maxAttempts - 1 && intervalMs > 0) {
      await new Promise((resolve) => setTimeout(resolve, intervalMs))
    }
  }
  return latest
}
