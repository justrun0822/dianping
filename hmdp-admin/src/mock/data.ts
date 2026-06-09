import type { Blog } from '@/types/blog'
import type { Order } from '@/types/order'
import type { Shop, ShopType } from '@/types/shop'
import type { User } from '@/types/user'
import type { SeckillVoucher, Voucher } from '@/types/voucher'

export const mockUsers: User[] = [
  { id: 1, phone: '13800001111', nickName: '橙子汽水', icon: 'https://fastly.jsdelivr.net/npm/@vant/assets/cat.jpeg', status: 1, createTime: '2026-05-20 10:20:00' },
  { id: 2, phone: '13900002222', nickName: '城市漫游者', icon: 'https://fastly.jsdelivr.net/npm/@vant/assets/apple-1.jpeg', status: 1, createTime: '2026-05-24 09:12:00' },
  { id: 3, phone: '13700003333', nickName: '周末吃什么', icon: 'https://fastly.jsdelivr.net/npm/@vant/assets/apple-2.jpeg', status: 0, createTime: '2026-06-01 18:32:00' },
  { id: 4, phone: '13600004444', nickName: '小林同学', icon: 'https://fastly.jsdelivr.net/npm/@vant/assets/cat.jpeg', status: 1, createTime: '2026-06-06 14:08:00' },
]

export const mockShopTypes: ShopType[] = [
  { id: 1, name: '美食', icon: 'Food', sort: 1, status: 1 },
  { id: 2, name: 'KTV', icon: 'Microphone', sort: 2, status: 1 },
  { id: 3, name: '酒店', icon: 'House', sort: 3, status: 1 },
  { id: 4, name: '丽人', icon: 'MagicStick', sort: 4, status: 1 },
  { id: 5, name: '景点', icon: 'Place', sort: 5, status: 1 },
]

export const mockShops: Shop[] = [
  { id: 1, name: '老城里火锅', typeId: 1, typeName: '美食', images: 'https://images.unsplash.com/photo-1569718212165-3a8278d5f624?w=800', area: '浦东新区', address: '世纪大道100号', avgPrice: 96, sold: 3288, comments: 621, score: 4.8, openHours: '10:00-23:30', status: 1, x: 121.51, y: 31.23 },
  { id: 2, name: '拾光里咖啡', typeId: 1, typeName: '美食', images: 'https://images.unsplash.com/photo-1501339847302-ac426a4a7cbb?w=800', area: '静安区', address: '南京西路218号', avgPrice: 48, sold: 1902, comments: 386, score: 4.7, openHours: '08:00-21:30', status: 1, x: 121.45, y: 31.23 },
  { id: 3, name: '云端精品酒店', typeId: 3, typeName: '酒店', images: 'https://images.unsplash.com/photo-1566073771259-6a8506099945?w=800', area: '黄浦区', address: '中山东一路66号', avgPrice: 699, sold: 892, comments: 208, score: 4.6, openHours: '全天营业', status: 1, x: 121.49, y: 31.24 },
  { id: 4, name: '星聚会KTV', typeId: 2, typeName: 'KTV', images: 'https://images.unsplash.com/photo-1514525253161-7a46d19cd819?w=800', area: '徐汇区', address: '漕溪北路88号', avgPrice: 128, sold: 1260, comments: 198, score: 4.5, openHours: '12:00-02:00', status: 0, x: 121.44, y: 31.19 },
]

export const mockVouchers: Voucher[] = [
  { id: 1, shopId: 1, shopName: '老城里火锅', title: '100元代金券', subTitle: '全场通用', rules: '周末及节假日可用', payValue: 7900, actualValue: 10000, type: 0, status: 1, createTime: '2026-05-10 10:00:00' },
  { id: 2, shopId: 1, shopName: '老城里火锅', title: '双人秒杀套餐', subTitle: '限量抢购', rules: '不可与其他优惠同享', payValue: 9900, actualValue: 16800, type: 1, status: 1, createTime: '2026-06-01 10:00:00' },
  { id: 3, shopId: 2, shopName: '拾光里咖啡', title: '50元下午茶券', subTitle: '工作日专享', rules: '14:00-17:00可用', payValue: 3800, actualValue: 5000, type: 0, status: 1, createTime: '2026-05-18 14:00:00' },
]

export const mockSeckillVouchers: SeckillVoucher[] = [
  { voucherId: 2, title: '双人秒杀套餐', shopName: '老城里火锅', stock: 86, beginTime: '2026-06-09 10:00:00', endTime: '2026-06-30 23:59:59', status: 1 },
  { voucherId: 4, title: '精品大床房秒杀', shopName: '云端精品酒店', stock: 0, beginTime: '2026-06-01 10:00:00', endTime: '2026-06-15 23:59:59', status: 2 },
]

export const mockBlogs: Blog[] = [
  { id: 1, userId: 1, userName: '橙子汽水', userIcon: 'https://fastly.jsdelivr.net/npm/@vant/assets/cat.jpeg', shopId: 1, shopName: '老城里火锅', title: '这家火锅值得排队', content: '牛油锅底香而不腻，毛肚和虾滑都很新鲜。', images: 'https://images.unsplash.com/photo-1569718212165-3a8278d5f624?w=800', liked: 238, comments: 36, status: 1, createTime: '2026-06-08 19:20:00' },
  { id: 2, userId: 2, userName: '城市漫游者', userIcon: 'https://fastly.jsdelivr.net/npm/@vant/assets/apple-1.jpeg', shopId: 2, shopName: '拾光里咖啡', title: '藏在街角的安静咖啡店', content: '适合带电脑坐一下午，手冲很稳定。', images: 'https://images.unsplash.com/photo-1501339847302-ac426a4a7cbb?w=800', liked: 156, comments: 19, status: 1, createTime: '2026-06-07 15:08:00' },
  { id: 3, userId: 3, userName: '周末吃什么', userIcon: 'https://fastly.jsdelivr.net/npm/@vant/assets/apple-2.jpeg', shopId: 3, shopName: '云端精品酒店', title: '江景房体验记录', content: '景观不错，但隔音还有提升空间。', images: 'https://images.unsplash.com/photo-1566073771259-6a8506099945?w=800', liked: 89, comments: 12, status: 0, createTime: '2026-06-06 12:30:00' },
]

export const mockOrders: Order[] = [
  { id: 19023812001, userId: 1, userName: '橙子汽水', voucherId: 2, voucherTitle: '双人秒杀套餐', shopName: '老城里火锅', payValue: 9900, status: 2, orderType: 1, createTime: '2026-06-09 10:00:12', payTime: '2026-06-09 10:00:28' },
  { id: 19023812002, userId: 2, userName: '城市漫游者', voucherId: 3, voucherTitle: '50元下午茶券', shopName: '拾光里咖啡', payValue: 3800, status: 1, orderType: 0, createTime: '2026-06-09 11:18:33' },
  { id: 19023812003, userId: 4, userName: '小林同学', voucherId: 2, voucherTitle: '双人秒杀套餐', shopName: '老城里火锅', payValue: 9900, status: 3, orderType: 1, createTime: '2026-06-08 20:10:05', payTime: '2026-06-08 20:10:20', useTime: '2026-06-09 18:20:00' },
]

export const mockAdmins = [
  { id: 1, username: 'admin', realName: '系统管理员', roleName: '超级管理员', phone: '13800000000', status: 1, createTime: '2026-01-01 09:00:00' },
  { id: 2, username: 'operator', realName: '运营专员', roleName: '运营管理员', phone: '13900000000', status: 1, createTime: '2026-05-01 09:00:00' },
]

export const mockRoles = [
  { id: 1, name: '超级管理员', code: 'SUPER_ADMIN', description: '拥有系统全部权限', status: 1, createTime: '2026-01-01 09:00:00' },
  { id: 2, name: '运营管理员', code: 'OPERATOR', description: '负责商户、优惠券及内容运营', status: 1, createTime: '2026-01-02 09:00:00' },
  { id: 3, name: '审核员', code: 'AUDITOR', description: '负责探店笔记和商户审核', status: 1, createTime: '2026-01-03 09:00:00' },
]

export const dashboardOverview = {
  users: 12860,
  shops: 386,
  orders: 26840,
  sales: 856320,
  todayUsers: 126,
  todayOrders: 438,
  todaySales: 28690,
  pendingBlogs: 12,
}

export const trendDates = ['06-03', '06-04', '06-05', '06-06', '06-07', '06-08', '06-09']
export const userTrend = [72, 86, 91, 108, 95, 118, 126]
export const orderTrend = [286, 312, 340, 328, 389, 406, 438]
export const salesTrend = [16800, 19200, 21500, 20800, 24600, 27100, 28690]
