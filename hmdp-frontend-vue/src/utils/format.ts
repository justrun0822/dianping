export const splitImages = (images?: string) =>
  images?.split(',').map((item) => item.trim()).filter(Boolean) || []

export const firstImage = (images?: string, fallback = '') => splitImages(images)[0] || fallback

export const formatPrice = (value?: number) => {
  if (value == null) return '0'
  return (value / 100).toFixed(value % 100 === 0 ? 0 : 2)
}

export const formatScore = (score?: number) => {
  if (score == null || score <= 0) return 0
  return score > 5 ? score / 10 : score
}

export const formatDistance = (distance?: number) => {
  if (distance == null || Number.isNaN(distance)) return ''
  return distance < 1000 ? `${Math.round(distance)}m` : `${(distance / 1000).toFixed(1)}km`
}

export const formatDate = (value?: string) => {
  if (!value) return '刚刚'
  const date = new Date(value)
  return Number.isNaN(date.getTime())
    ? value
    : `${date.getMonth() + 1}月${date.getDate()}日`
}
