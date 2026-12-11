import { request, write } from '../../../shared/http/client'

export interface Page<T> {
  records: T[]
  total: number
}
export interface FileEntry {
  id: string
  ownerId: string
  ownerUsername: string | null
  name: string
  mediaType: string | null
  byteSize: number
  status: 'PENDING' | 'READY' | 'FAILED' | 'DELETE_PENDING' | 'DELETED'
  createdAt: string
  referenceCount: number
  cleanupAttempts: number
  cleanupLastAt: string | null
  cleanupNextAt: string | null
  cleanupError: string | null
}
export interface NoticeContent {
  body: string
  bodyFormat?: 'TEXT' | 'RICH_HTML'
  bodyHtml?: string | null
}
export interface Notice extends NoticeContent {
  id: string
  title: string
  audience: 'ALL' | 'TARGETED'
  status: 'DRAFT' | 'PUBLISHED' | 'WITHDRAWN'
  expiresAt: string | null
  publishedAt: string | null
  version: number
  read: boolean
}
export interface Attachment {
  id: string
  name: string
  byteSize: number
}
export interface NoticeDetails {
  notice: Notice
  users?: string[]
  attachments: Attachment[]
}

export const fileNoticeReferences = (id: string, pageNum: number) =>
  request<Page<Pick<Notice, 'id' | 'title' | 'status'>>>(
    `/api/v1/files/${id}/notice-references?pageNum=${pageNum}`,
  )

export const fileList = (manage: boolean, page: number, filters: Record<string, string> = {}) =>
  request<Page<FileEntry>>(
    (manage ? '/api/v1/files' : '/api/v1/me/files') +
      '?' +
      new URLSearchParams({ pageNum: String(page), ...filters }),
  )

export function upload(file: File, key: string) {
  const body = new FormData()
  body.append('file', file)
  return request<FileEntry>('/api/v1/me/files', {
    method: 'POST',
    body,
    headers: { 'Idempotency-Key': key },
  })
}

export const noticeList = (manage: boolean, page: number, filter: string) =>
  request<Page<Notice>>(
    (manage ? '/api/v1/notices' : '/api/v1/me/notices') +
      '?' +
      new URLSearchParams({ pageNum: String(page), [manage ? 'status' : 'unreadOnly']: filter }),
  )
export const noticeDetails = (manage: boolean, id: string) =>
  request<NoticeDetails>((manage ? '/api/v1/notices/' : '/api/v1/me/notices/') + id)
export const noticeChange = <T>(suffix: string, value: unknown, method: string, version?: number) =>
  write<T>(
    '/api/v1/notices' + suffix,
    value,
    method,
    version ? { 'If-Match': '"' + version + '"' } : undefined,
  )
