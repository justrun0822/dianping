import { request } from './request'
import type { UploadAsset } from '@/types'

export const uploadAsset = (file: File) => {
  const formData = new FormData()
  formData.append('file', file)
  return request<UploadAsset | string>({
    url: '/upload/blog',
    method: 'POST',
    data: formData,
    headers: { 'Content-Type': 'multipart/form-data' },
  })
}

export const extractUploadedUrl = (payload: UploadAsset | string): string => {
  if (typeof payload === 'string') return payload
  return payload.url
}

export const uploadImage = async (file: File): Promise<string> => {
  const payload = await uploadAsset(file)
  return extractUploadedUrl(payload)
}

export const deleteUploadedAsset = (assetId: number) =>
  request<void>({
    url: `/upload/blog/${assetId}`,
    method: 'DELETE',
  })
