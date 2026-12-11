const modules: Record<string, string> = {
  audit: '审计管理',
  authorization: '菜单与权限',
  http: '请求处理',
  organization: '组织管理',
  security: '认证与会话',
  systemmanagement: '系统管理',
  user: '用户管理',
}

export const auditModule = (code: string) => modules[code] || code

/** 优先显示登录账号，区分系统任务和匿名操作。 */
export function auditActor(actor: string, account?: string | null) {
  if (account) return account
  if (actor === 'anonymous') return '匿名访问'
  if (actor === 'system') return '系统'
  return actor
}
