export interface User {
  id: number
  icon: string
  nickName: string
  phone: string
  status: number
  createTime: string
  lastLoginTime?: string
}

export interface AdminUser {
  id: number
  username: string
  realName: string
  roleName: string
  phone: string
  status: number
  createTime: string
}

export interface Role {
  id: number
  name: string
  code: string
  description: string
  status: number
  createTime: string
}

export type UserItem = User
export type AdminUserItem = AdminUser
export type RoleItem = Role
