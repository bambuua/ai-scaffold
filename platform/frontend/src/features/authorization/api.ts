import { request, write } from '../../shared/http/client'
import type { Page } from '../../shared/types/page'
import type { MenuNode, MenuCreate, CatalogEntry, MenuType } from './types'
export interface MenuFilter {
  layout?: boolean
  parentId?: string | null
  searchMode?: string
  keyword?: string
  type?: string
  status?: string
  pageNum?: number
  pageSize?: number
}
/** 查询参数不发送空值，直属与全局查询使用明确模式。 */
export function menuPage(filter: MenuFilter) {
  const q = new URLSearchParams()
  Object.entries(filter).forEach(([key, value]) => {
    if (value !== null && value !== undefined && value !== '') q.set(key, String(value))
  })
  return request<Page<MenuNode>>('/api/v1/menu-nodes?' + q)
}
export const menuDetail = (id: string) => request<MenuNode>('/api/v1/menu-nodes/' + id)
export const menuImpact = (id: string) =>
  request<{
    descendants: number
    roleReferences: number
    roleIntegrationReady: boolean
    protectedNode: boolean
  }>('/api/v1/menu-nodes/' + id + '/impact')
export const createMenu = (body: MenuCreate) => write<MenuNode>('/api/v1/menu-nodes', body)
export const editMenu = (
  node: MenuNode,
  body: Pick<MenuCreate, 'name' | 'iconKey' | 'sortOrder' | 'hidden' | 'description' | 'routePath'>,
) =>
  write<MenuNode>('/api/v1/menu-nodes/' + node.id, body, 'PUT', { 'If-Match': `"${node.version}"` })
export const menuAction = (node: MenuNode, action: string, body: unknown) =>
  write<MenuNode | undefined>(`/api/v1/menu-nodes/${node.id}/${action}`, body, 'POST', {
    'If-Match': `"${node.version}"`,
  })
export const menuCatalog = (type: MenuType, ownerPageKey?: string) =>
  request<Page<CatalogEntry>>(
    `/api/v1/menu-page-catalog?type=${type}&pageSize=100` +
      (ownerPageKey ? '&ownerPageKey=' + encodeURIComponent(ownerPageKey) : ''),
  )
/** 直属候选按数据库页码分批读取，不能只显示首100条。 */
export async function menuChildren(parentId: string | null) {
  const result: MenuNode[] = []
  for (let pageNum = 1; ; pageNum++) {
    const page = await menuPage({ parentId, pageNum, pageSize: 100 })
    result.push(...page.items)
    if (result.length >= page.total || page.items.length === 0) return result
  }
}
