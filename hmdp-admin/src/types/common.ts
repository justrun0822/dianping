export interface ApiResponse<T> {
  success: boolean
  data: T
  errorMsg?: string
  total?: number
  errorCode?: string
  requestId?: string
}

export interface PageResult<T> {
  records: T[]
  total: number
  current: number
  size: number
}

export interface PageQuery {
  current: number
  size: number
  keyword?: string
  status?: number | string
  typeId?: number | string
  shopId?: number | string
  type?: number | string
  startDate?: string
  endDate?: string
}

export interface AdminInfo {
  id: number
  username: string
  name: string
  avatar: string
  roles: string[]
  permissions: string[]
}
