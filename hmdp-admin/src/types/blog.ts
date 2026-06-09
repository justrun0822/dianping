export interface Blog {
  id: number
  userId: number
  userName: string
  userIcon: string
  shopId: number
  shopName: string
  title: string
  content: string
  images: string
  liked: number
  comments: number
  status: number
  createTime: string
}

export type BlogItem = Blog
