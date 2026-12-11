/** 菜单服务契约；显隐不等于接口授权。 */
export type MenuType = 'DIRECTORY' | 'PAGE' | 'BUTTON'
export type MenuStatus = 'ENABLED' | 'DISABLED'
export interface MenuNode {
  id: string
  code: string
  name: string
  type: MenuType
  parentId: string | null
  routePath: string | null
  pageKey: string | null
  actionKey: string | null
  permissionCode: string | null
  iconKey: string | null
  sortOrder: number
  status: MenuStatus
  hidden: boolean
  description: string | null
  protectedNode: boolean
  version: number
  updatedAt: string | null
  updatedBy: string
  ancestorPath: string[]
  hasChildren: boolean
  effectiveEnabled: boolean
}
export interface NavNode {
  id: string
  name: string
  pageKey: string | null
  path: string | null
  /** 当前发行白名单图标，空值不显示装饰图标。 */
  iconKey: string | null
  children: NavNode[]
}
export interface Navigation {
  items: NavNode[]
  buttons: string[]
  menuRevision: number
}
export interface CatalogEntry {
  key: string
  name: string
  ownerPageKey: string
  permissionCode: string
  path: string
}
export interface MenuCreate {
  code: string | null
  name: string
  type: MenuType
  parentId: string | null
  pageKey: string | null
  routePath?: string | null
  actionKey: string | null
  iconKey: string | null
  sortOrder: number
  status: MenuStatus
  hidden: boolean
  description: string | null
}
export const typeLabels: Record<MenuType, string> = {
  DIRECTORY: '目录',
  PAGE: '页面',
  BUTTON: '按钮',
}
