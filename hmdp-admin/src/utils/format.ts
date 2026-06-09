export const formatMoney = (value: number) => `¥${value.toFixed(2)}`
export const formatDateTime = (value?: string) => value || '-'
export const formatNumber = (value: number) => new Intl.NumberFormat('zh-CN').format(value)
