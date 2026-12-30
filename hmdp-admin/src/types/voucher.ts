export interface Voucher {
  id: number
  shopId: number
  shopName: string
  title: string
  subTitle: string
  rules: string
  actualValue: number
  payValue: number
  type: number
  status: number
  createTime: string
}

export interface SeckillVoucher {
  voucherId: number
  shopId?: number
  title: string
  shopName: string
  subTitle?: string
  rules?: string
  payValue?: number
  actualValue?: number
  stock: number
  beginTime: string
  endTime: string
  status: number
}

export type VoucherItem = Voucher
export type SeckillItem = SeckillVoucher
