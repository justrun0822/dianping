import { request } from './request'

export const uploadImage = (file: File) => {
  const formData = new FormData()
  formData.append('file', file)
  return request<string>({
    url: '/upload/blog',
    method: 'POST',
    data: formData,
    headers: { 'Content-Type': 'multipart/form-data' },
  })
}
