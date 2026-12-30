import { describe, expect, it, vi } from 'vitest'
import client from './request'
import { pollVoucherOrderStatus } from './voucher'

describe('pollVoucherOrderStatus', () => {
  it('polls until the order transitions from PENDING to SUCCEEDED', async () => {
    const spy = vi.spyOn(client, 'request')
      .mockResolvedValueOnce({ data: { success: true, data: { orderId: 1001, status: 'PENDING' } } })
      .mockResolvedValueOnce({ data: { success: true, data: { orderId: 1001, status: 'SUCCEEDED' } } })

    const outcome = await pollVoucherOrderStatus(1001, { maxAttempts: 5, intervalMs: 0 })

    expect(outcome).toEqual({ orderId: 1001, status: 'SUCCEEDED' })
    expect(spy).toHaveBeenCalledTimes(2)
    spy.mockRestore()
  })

  it('stops immediately when the order fails and is rolled back', async () => {
    const spy = vi.spyOn(client, 'request')
      .mockResolvedValueOnce({ data: { success: true, data: { orderId: 1002, status: 'FAILED' } } })

    const outcome = await pollVoucherOrderStatus(1002, { maxAttempts: 5, intervalMs: 0 })

    expect(outcome).toEqual({ orderId: 1002, status: 'FAILED' })
    expect(spy).toHaveBeenCalledTimes(1)
    spy.mockRestore()
  })
})
