export type Kind = 'INSTITUTION' | 'DEPARTMENT'
export interface Organization {
  /** 稳定对象或任务标识。 */
  id: string
  /** 组织类型标识，不用展示文案判断业务。 */
  kind: Kind
  /** 部门唯一所属机构；机构投影取自身ID，创建请求按类型分离。 */
  institutionId: string
  /** 部门实际所属机构名称，汇总查询中用于区分来源。 */
  institutionName: string | null
  /** 同类型直接上级，null表示顶级。 */
  parentId: string | null
  /** 稳定唯一编码，创建后不可编辑或复用。 */
  code: string
  /** 组织显示名称，同级规范化后唯一。 */
  name: string
  /** 组织类型字典编码，部门可空。 */
  typeCode: string | null
  /** 机构简称，部门不写入此字段。 */
  shortName: string | null
  /** 负责人用户ID，用户能力未接入时为空。 */
  managerUserId: string | null
  /** 机构联系人，部门不写入此字段。 */
  contactName: string | null
  /** 机构联系电话文本，部门不写入此字段。 */
  contactPhone: string | null
  /** 可空业务描述，最多500字。 */
  description: string | null
  /** 同级排序，0至999999。 */
  sortOrder: number
  /** 稳定生命周期或任务状态标识。 */
  status: 'ACTIVE' | 'DISABLED'
  /** 乐观锁版本，写入必须携带读取值。 */
  version: number
  /** UTC创建时间。 */
  createdAt: string
  /** UTC最后更新时间。 */
  updatedAt: string
  /** 根至当前节点的ID路径，非名称路径。 */
  path: string[]
  /** 直属同类型下级数，不含全部后代。 */
  childCount: number
  /** 机构直属部门数，部门投影为0。 */
  departmentCount: number
  /** 成员数；未接入时为null，不能当作0。 */
  memberCount: number | null
  /** 是否具备真实成员查询能力。 */
  membersAvailable: boolean
}
export interface OrganizationInput {
  /** 稳定唯一编码，创建后不可编辑或复用。 */
  code: string
  /** 组织显示名称，同级规范化后唯一。 */
  name: string
  /** 部门唯一所属机构；机构投影取自身ID，创建请求按类型分离。 */
  institutionId: string | null
  /** 同类型直接上级，null表示顶级。 */
  parentId: string | null
  /** 组织类型字典编码，部门可空。 */
  typeCode: string | null
  /** 机构简称，部门不写入此字段。 */
  shortName: string | null
  /** 负责人用户ID，用户能力未接入时为空。 */
  managerUserId: string | null
  /** 机构联系人，部门不写入此字段。 */
  contactName: string | null
  /** 机构联系电话文本，部门不写入此字段。 */
  contactPhone: string | null
  /** 可空业务描述，最多500字。 */
  description: string | null
  /** 同级排序，0至999999。 */
  sortOrder: number
}
export interface Filters {
  /** 部门唯一所属机构；机构投影取自身ID，创建请求按类型分离。 */
  institutionId?: string
  /** 同类型直接上级，null表示顶级。 */
  parentId?: string
  /** 可空名称或编码搜索词。 */
  keyword?: string
  /** 稳定生命周期或任务状态标识。 */
  status?: string
  /** 可空类型字典筛选。 */
  type?: string
  /** 从1开始的页码，筛选变化重置。 */
  pageNum?: number
  /** 数据库单页条数，允许1至100。 */
  pageSize?: number
  /** 是否汇总所选机构及全部下级机构的部门。 */
  includeSubInstitutions?: boolean
}
export interface DictionaryOption {
  /** 组织类型标识，不用展示文案判断业务。 */
  kind: Kind
  /** 稳定唯一编码，创建后不可编辑或复用。 */
  code: string
  /** 显示文案，不作为稳定业务标识。 */
  label: string
  /** 停用项仍用于历史标签展示。 */
  enabled: boolean
}
export interface Impact {
  /** 只读预览是否允许继续，执行阶段仍需重验。 */
  canProceed: boolean
  /** 当前可展示的依赖类别及数量。 */
  visibleDependencies: { type: string; count: number }[]
  /** 是否存在不可披露详情的依赖。 */
  restrictedDependency: boolean
  /** 状态未知的依赖来源，不解释为无依赖。 */
  unknown: string[]
}
export interface AuditEntry {
  /** 稳定对象或任务标识。 */
  id: string
  /** 审计操作者标识。 */
  actor: string
  /** 固定审计操作标识。 */
  action: string
  /** 审计成功或拒绝结果。 */
  result: string
  /** 已脱敏的审计JSON，显示时按文本处理。 */
  detail: string
  /** 本地请求关联标识，非分布式追踪凭据。 */
  traceId: string
  /** 审计发生时间。 */
  occurredAt: string
}
export interface ImportPreview {
  /** 稳定对象或任务标识。 */
  id: string
  /** 稳定生命周期或任务状态标识。 */
  status: 'READY' | 'INVALID' | 'COMMITTED'
  /** 候选导入行数，不包括表头。 */
  rowCount: number
  /** 逐行校验错误列表，非空任务不可提交。 */
  errors: { kind: string; row: number; code: string; message: string }[]
  /** 预检确认令牌，不替代登录和任务归属校验。 */
  previewToken: string
  /** 预检到期的UTC时间。 */
  expiresAt: string
}
