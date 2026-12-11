import { request, write } from '../../../shared/http/client'
import type { Page } from '../../../shared/types/page'
import type { UserAccount, UserInput } from '../types/user'
/** 筛选只发送有效值，避免undefined/null变成文本。 */
export function users(filters: Record<string, unknown>) {
  const query = new URLSearchParams()
  Object.entries(filters).forEach(([key, value]) => {
    if (value !== null && value !== undefined && value !== '') query.set(key, String(value))
  })
  return request<Page<UserAccount>>(`/api/v1/users?${query}`)
}
export const user = (id: string) => request<UserAccount>(`/api/v1/users/${id}`)
export const createUser = (input: UserInput) => write<UserAccount>('/api/v1/users', input)
export function updateUser(item: UserAccount, input: UserInput) {
  const {
    username: _username,
    institutionId: _institutionId,
    departmentId: _departmentId,
    ...profile
  } = input
  return write<UserAccount>(
    `/api/v1/users/${item.id}`,
    { ...profile, version: item.version },
    'PATCH',
  )
}
export const userAction = (id: string, action: string, input: Record<string, unknown>) =>
  write<UserAccount>(`/api/v1/users/${id}/${action}`, input)
export const userHistory = (id: string, pageNum = 1) =>
  request<Page<Record<string, unknown>>>(
    `/api/v1/users/${id}/organization-history?pageNum=${pageNum}&pageSize=20`,
  )
export const userAudits = (id: string) =>
  request<import('../../organization/types/organization').AuditEntry[]>(
    `/api/v1/users/${id}/audits`,
  )
