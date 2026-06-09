export interface Shop {
  id: number
  images: string
  name: string
  typeId: number
  typeName: string
  score: number
  avgPrice: number
  address: string
  area: string
  x: number
  y: number
  phone?: string
  openHours: string
  description?: string
  sold: number
  comments: number
  status: number
  createTime?: string
}

export interface ShopType {
  id: number
  icon: string
  name: string
  sort: number
  status: number
}

export type ShopItem = Shop
export type ShopTypeItem = ShopType
