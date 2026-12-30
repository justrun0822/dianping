import { request } from './request'

interface UploadAsset {
  id: number
  url: string
  contentType: string
  size: number
}

export const uploadAdminImage = async (file: File): Promise<string> => {
  const formData = new FormData()
  formData.append('file', file)
  const payload = await request<UploadAsset | string>({
    url: '/upload/blog',
    method: 'POST',
    data: formData,
    headers: { 'Content-Type': 'multipart/form-data' },
  })
  return typeof payload === 'string' ? payload : payload.url
}
