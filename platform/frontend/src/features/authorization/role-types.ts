/** 角色资料与授权集合分开，version不等于authRevision。 */
export interface Role {
  /** 稳定ID。 */ id: string
  /** 永久代码。 */ code: string
  /** 显示名。 */ name: string
  /** 可空说明。 */ description: string | null
  /** 角色类型。 */ kind: 'CUSTOM' | 'BUILTIN'
  /** 启停。 */ status: 'ENABLED' | 'DISABLED'
  /** 排序。 */ sortOrder: number
  /** 当前成员数。 */ memberCount: number
  /** 资料版本。 */ version: number
  /** 更新时间，UTC。 */ updatedAt: string | null
}
export interface Grants {
  menuIds: string[]
  permissionCodes: string[]
  authRevision: number
}
export interface PermissionDefinition {
  code: string
  name: string
  module: string
  resourceType: string
  action: string
  dataMode: string
  risk: string
  requires: string[]
}
export interface PermissionPoint {
  definition: PermissionDefinition
  apiBindings: { method: string; path: string; permissionCode: string; kind: string }[]
}
export interface Member {
  /** 当前机构显示名。 */ institutionName: string | null
  /** 当前部门显示名。 */ departmentName: string | null
  /** 角色关联UTC时间。 */ joinedAt: string | null
  userId: string
  profile: {
    id: string
    username: string
    displayName: string
    institutionId: string
    departmentId: string | null
    status: string
  } | null
}
