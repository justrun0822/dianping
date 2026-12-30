export interface Order {
  id: string | number
  userId: number
  userName: string
  voucherId: number
  voucherTitle: string
  shopName: string
  payValue: number
  status: number
  orderType: number
  createTime: string
  payTime?: string
  useTime?: string
}

export type OrderItem = Order
