import { request, write } from '../../shared/http/client'
import type { MenuNode } from './types'
import type { PermissionDefinition } from './role-types'

/** 自动扫描登记的实际接口，管理页面不能伪造路径或业务安全边界。 */
export interface ApiResource {
  id: string
  method: string
  path: string
  name: string
  permissionCode: string
  enabled: boolean
}
/** 角色三个集合彼此独立；关联只是可选复制建议。 */
export interface ResourceGrants {
  menuIds: string[]
  buttonIds: string[]
  apiIds: string[]
  nodes: MenuNode[]
  apis: ApiResource[]
  bindings: Record<string, string[]>
  points: PermissionDefinition[]
  authRevision: number
  menuRevision: number
}
export interface ApiBindings {
  apiIds: string[]
  apis: ApiResource[]
  menuRevision: number
}
export const readResourceGrants = (id: string) =>
  request<ResourceGrants>(`/api/v1/roles/${id}/resource-grants`)
export const saveResourceGrants = (id: string, revision: number, body: unknown) =>
  write(`/api/v1/roles/${id}/resource-grants`, body, 'PUT', { 'If-Match': `"${revision}"` })
export const readApiBindings = (id: string) =>
  request<ApiBindings>(`/api/v1/menu-nodes/${id}/api-bindings`)
export const saveApiBindings = (id: string, revision: number, body: unknown) =>
  write(`/api/v1/menu-nodes/${id}/api-bindings`, body, 'PUT', { 'If-Match': `"${revision}"` })
