import { request, write } from '../../shared/http/client'
import type { MenuNode } from './types'
import type { Grants, PermissionDefinition, Role } from './role-types'
import type { Page } from '../../shared/types/page'
import version from '../../../../catalog/pages.version.generated.json'

/** 当前制品已交付页面，不包含源码路径。 */
export interface FunctionSpec {
  /** 稳定页面键。 */ pageKey: string
  /** 中文功能名。 */ name: string
  /** 业务模块。 */ module: string
  /** 已兼容hash路径。 */ path: string
  /** 页面最小读取权。 */ permissionCode: string
  /** 维护用途。 */ description: string
  /** 真实已交付按钮。 */ actions: { actionKey: string; name: string; permissionCode: string }[]
}
/** 实际MVC接口与访问声明。 */
export interface ApiBinding {
  /** 接口中文用途，由代码声明。 */
  name: string
  method: string
  path: string
  permissionCode: string | null
  kind: 'PUBLIC' | 'SELF' | 'PROTECTED'
  handler: string
}
export interface FunctionRow {
  page: FunctionSpec
  menu: MenuNode | null
}
export interface ApiRow {
  binding: ApiBinding
  operation: PermissionDefinition | null
}
/** 原始集合完整返回，筛选仅改变视图，避免丢失其他功能的授权。 */
export interface FunctionalGrants {
  /** 前后端模块声明必须来自同一版本。 */
  pageDigest: string
  grants: Grants
  nodes: MenuNode[]
  pages: FunctionSpec[]
  points: PermissionDefinition[]
  bindings: ApiBinding[]
  catalogRevision: string
}
type CatalogFilters = Record<string, string | number | null | undefined>

/** 清空下拉条件时不发送空值，页码和数值条件仍正常传递。 */
function query(values: CatalogFilters) {
  return new URLSearchParams(
    Object.entries(values)
      .filter(([, v]) => v !== '' && v != null)
      .map(([k, v]) => [k, String(v)]),
  )
}
export const functionCatalog = (filter: CatalogFilters) =>
  request<Page<FunctionRow> & { catalogRevision: string }>(
    '/api/v1/function-catalog?' + query(filter),
  )
export const apiCatalog = (filter: CatalogFilters) =>
  request<Page<ApiRow>>('/api/v1/api-catalog?' + query(filter))
export const mountPage = (body: unknown) =>
  write<MenuNode>('/api/v1/menu-nodes/mount-page', body, 'POST', {
    'X-Frontend-Catalog': version.pageDigest,
  })
/** 菜单引用角色采用数据库精确分页。 */
export const menuReferences = (id: string, pageNum = 1, pageSize = 20) =>
  request<Page<Pick<Role, 'id' | 'code' | 'name' | 'status' | 'kind'>>>(
    `/api/v1/menu-nodes/${id}/roles?pageNum=${pageNum}&pageSize=${pageSize}`,
  )
export const pageActions = (id: string) =>
  request<{ page: MenuNode; items: MenuNode[] }>(`/api/v1/menu-nodes/${id}/actions`)
export const setActionPresentation = (page: MenuNode, body: unknown) =>
  write(`/api/v1/menu-nodes/${page.id}/action-presentation`, body, 'PUT', {
    'If-Match': `"${page.version}"`,
  })
export async function functionalGrants(id: string) {
  const result = await request<FunctionalGrants>(`/api/v1/roles/${id}/functional-grants`)
  if (result.pageDigest !== version.pageDigest)
    throw new Error('页面版本与服务端不一致，请刷新或发布配套前端后重试')
  return result
}
export const saveFunctionalGrants = (id: string, revision: number, body: unknown) =>
  write(`/api/v1/roles/${id}/functional-grants`, body, 'PUT', {
    'If-Match': `"${revision}"`,
    'X-Frontend-Catalog': version.pageDigest,
  })
