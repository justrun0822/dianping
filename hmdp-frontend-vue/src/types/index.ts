export interface ApiResponse<T> {
  success: boolean
  errorMsg?: string
  data: T
  total?: number
  errorCode?: string
  requestId?: string
}

export interface UserInfo {
  id: number
  nickName: string
  icon?: string
  phone?: string
  role?: 'USER' | 'ADMIN'
}

export class ApiError extends Error {
  constructor(
    message: string,
    public readonly status?: number,
    public readonly errorCode?: string,
    public readonly requestId?: string,
  ) {
    super(message)
    this.name = 'ApiError'
  }
}

export interface LoginForm {
  phone: string
  code: string
}

export interface ShopType {
  id: number
  name: string
  icon?: string
  sort?: number
}

export interface Shop {
  id: number
  name: string
  typeId?: number
  images: string
  area?: string
  address: string
  x?: number
  y?: number
  avgPrice?: number
  sold?: number
  comments?: number
  score?: number
  openHours?: string
  distance?: number
  phone?: string
  description?: string
}

export interface Voucher {
  id: number
  shopId: number
  title: string
  subTitle?: string
  rules?: string
  payValue: number
  actualValue: number
  type?: number
  status?: number
  stock?: number
  beginTime?: string
  endTime?: string
}

export interface VoucherOrderStatus {
  orderId: number
  status: 'PENDING' | 'SUCCEEDED' | 'FAILED'
}

export interface UploadAsset {
  id: number
  url: string
  contentType: string
  size: number
}

export interface Blog {
  id: number
  shopId?: number
  userId: number
  icon?: string
  name?: string
  isLike?: boolean
  isFollow?: boolean
  title: string
  images: string
  content: string
  liked: number
  comments?: number
  hotScore?: number
  createTime?: string
}

export interface BlogComment {
  id: number
  userId: number
  nickName: string
  icon?: string
  blogId: number
  parentId?: number
  answerId?: number
  content: string
  liked?: number
  createTime?: string
}

export type BlogHotRankType = 'day' | 'week' | 'month'

export interface ScrollResult<T> {
  list: T[]
  minTime: number
  offset: number
}

export interface UserStats {
  followingCount: number
  fansCount: number
  likedTotal: number
  monthSignCount: number
  monthPoints: number
}

export interface FollowUser extends UserInfo {
  isFollow: boolean
  noteCount?: number
  commonCount?: number
}
