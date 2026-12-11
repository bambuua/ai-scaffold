import { request, write } from '../../shared/http/client'
import type { Page } from '../../shared/types/page'
import type { Role, Grants, PermissionPoint, Member } from './role-types'
/** 管理列表始终使用页码/总数，过滤值不拼入SQL。 */
export function rolePage(filter: Record<string, string | number | null | undefined> = {}) {
  const q = new URLSearchParams()
  Object.entries(filter).forEach(([k, v]) => {
    if (v !== '' && v != null) q.set(k, String(v))
  })
  return request<Page<Role>>('/api/v1/roles?' + q)
}
export const roleDetail = (id: string) => request<Role>('/api/v1/roles/' + id)
export const roleGrants = (id: string) => request<Grants>('/api/v1/roles/' + id + '/permissions')
export const permissionPage = (pageNum = 1) =>
  request<Page<PermissionPoint>>('/api/v1/permission-catalog?pageSize=100&pageNum=' + pageNum)
export const createRole = (body: unknown) => write<Role>('/api/v1/roles', body)
export const editRole = (role: Role, body: unknown) =>
  write<Role>('/api/v1/roles/' + role.id, body, 'PUT', { 'If-Match': `"${role.version}"` })
export const roleAction = (role: Role, action: string, body: unknown) =>
  write<Role | undefined>(`/api/v1/roles/${role.id}/${action}`, body, 'POST', {
    'If-Match': `"${role.version}"`,
  })
export const saveGrants = (id: string, version: number, body: unknown) =>
  write<{ authRevision: number }>(`/api/v1/roles/${id}/permissions`, body, 'PUT', {
    'If-Match': `"${version}"`,
  })
export const roleMembers = (id: string, pageNum: number, pageSize: number, username = '') =>
  request<Page<Member> & { authRevision: number }>(
    `/api/v1/roles/${id}/members?pageNum=${pageNum}&pageSize=${pageSize}&username=${encodeURIComponent(username)}`,
  )
export const changeMembers = (id: string, version: number, body: unknown) =>
  write<{ authRevision: number }>(`/api/v1/roles/${id}/members`, body, 'POST', {
    'If-Match': `"${version}"`,
  })
export const userRoles = (id: string) =>
  request<{ roles: Role[]; authRevision: number }>(`/api/v1/users/${id}/roles`)
export const saveUserRoles = (id: string, version: number, body: unknown) =>
  write<{ authRevision: number }>(`/api/v1/users/${id}/roles`, body, 'PUT', {
    'If-Match': `"${version}"`,
  })

/** 同一页候选只发一次检查请求，避免N+1与已有关联重复选择。 */
export const existingMembers = (id: string, userIds: string[]) =>
  write<string[]>(`/api/v1/roles/${id}/member-checks`, { userIds })
