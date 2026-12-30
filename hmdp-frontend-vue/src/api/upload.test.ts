import { describe, expect, it } from 'vitest'
import { extractUploadedUrl } from './upload'

describe('upload helpers', () => {
  it('extracts url from UploadAssetDTO object returned by backend', () => {
    expect(extractUploadedUrl({
      id: 12,
      url: '/uploads/blogs/a/b/file.png',
      contentType: 'image/png',
      size: 2048,
    })).toBe('/uploads/blogs/a/b/file.png')
  })

  it('keeps plain string urls compatible', () => {
    expect(extractUploadedUrl('/uploads/blogs/plain.jpg')).toBe('/uploads/blogs/plain.jpg')
  })
})
