import { request } from './client'

export interface BrandImage {
  key: string
  label: string
  maxBytes: number
  version: number
  configured: boolean
}

/** 公开接口仅给出当前图片状态，URL 始终使用同源固定路由。 */
export const loadBrandImages = () => request<BrandImage[]>('/api/v1/branding')

export function brandImageUrl(image?: BrandImage) {
  return image?.configured
    ? '/api/v1/branding/' + encodeURIComponent(image.key) + '/image/' + image.version
    : ''
}
