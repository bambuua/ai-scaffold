import { computed, shallowRef } from 'vue'
import { request } from '../../../shared/http/client'
import pages from '../../../../../catalog/pages.generated.json'

import type { Navigation } from '../types'
const buttonCodes = new Set(pages.flatMap((p) => p.actions.map((a) => a.actionKey)))

/** 只用于展示和刷新；服务端仍独立校验每个动作及资源范围。 */
export interface Access {
  /** 当前明确权限点，不能据此认为拥有全部数据。 */
  permissions: string[]
  /** 有效角色来源。 */
  roleCodes: string[]
  /** 授权版本。 */
  authRevision: number
  /** 发行目录版本。 */
  catalogVersion: number
  /** 独立引导身份。 */
  bootstrap: boolean
  /** 用于界面判断明确授权的请求方法和路径模板。 */
  endpoints?: string[]
}
const emptyAccess: Access = {
  permissions: [],
  roleCodes: [],
  authRevision: 0,
  catalogVersion: 0,
  bootstrap: false,
}
const emptyNavigation: Navigation = { items: [], buttons: [], menuRevision: 0 }
const snapshot = shallowRef({ access: emptyAccess, navigation: emptyNavigation })
let generation = 0

export const access = computed(() => snapshot.value.access)
export const navigation = computed(() => snapshot.value.navigation)
/** 当前主体独立获授的界面按钮。 */
export const visibleActions = computed(() => navigation.value.buttons)

/** 退出或重新建立会话时作废在途响应。 */
export function clearAccess() {
  generation++
  snapshot.value = { access: emptyAccess, navigation: emptyNavigation }
}

/** 只提交同一轮取得的导航和权限，较早请求完成时丢弃其结果。 */
export async function refreshAccess() {
  const token = ++generation
  try {
    const [nav, permissions] = await Promise.all([
      request<Navigation>('/api/v1/me/navigation'),
      request<Access>('/api/v1/me/permissions'),
    ])
    if (token !== generation) return false
    snapshot.value = { navigation: nav, access: permissions }
    return true
  } catch (err) {
    if (token === generation) throw err
    return false
  }
}
/** 精确接口可以独立授予，不能按共用业务点推断其他URL可用。 */
export function canApi(method: string, path: string) {
  return access.value.bootstrap || !!access.value.endpoints?.includes(`${method} ${path}`)
}
/** 界面按钮按明确展示集合判断；接口、事务及数据范围仍由服务端独立拒绝或放行。 */
export function can(code: string) {
  if (access.value.bootstrap) return true
  if (buttonCodes.has(code)) return visibleActions.value.includes(code)
  if (!access.value.permissions.includes(code)) return false
  return true
}
