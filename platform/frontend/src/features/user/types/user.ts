/** 用户业务状态，认证能力单独展示。 */
export type UserStatus = 'ACTIVE' | 'DISABLED' | 'CLOSED'
export interface UserAccount {
  /** 稳定用户ID，不随组织变化。 */
  id: string
  /** 规范化账号，创建后不可变且不可复用。 */
  username: string
  /** 可修改显示姓名。 */
  displayName: string
  /** 唯一所属机构ID。 */
  institutionId: string
  /** 机构当前显示名。 */
  institutionName: string | null
  /** 可空部门ID，空表示机构直属。 */
  departmentId: string | null
  /** 部门当前显示名。 */
  departmentName: string | null
  /** 非唯一工号，不用于认证。 */
  employeeNo: string | null
  /** 联系邮箱，列表脱敏、详情按权限展示。 */
  email: string | null
  /** 联系电话，列表脱敏。 */
  phone: string | null
  /** 纯文本说明。 */
  description: string | null
  /** 账号业务生命周期。 */
  status: UserStatus
  /** 当前状态变更原因。 */
  statusReason: string | null
  /** 写入必须携带的乐观锁版本。 */
  version: number
  /** UTC更新时间。 */
  updatedAt: string
  /** 认证能力是否实际接入，不等同业务启用状态。 */
  authenticationAvailable: boolean
}
export interface UserInput {
  /** 规范化账号，创建后不可变且不可复用。 */
  username: string
  /** 可修改显示姓名。 */
  displayName: string
  /** 唯一所属机构ID。 */
  institutionId: string | null
  /** 可空部门ID，空表示机构直属。 */
  departmentId: string | null
  /** 非唯一工号，不用于认证。 */
  employeeNo: string | null
  /** 联系邮箱，列表脱敏、详情按权限展示。 */
  email: string | null
  /** 联系电话，列表脱敏。 */
  phone: string | null
  /** 纯文本说明。 */
  description: string | null
}
export const statusLabels: Record<UserStatus, string> = {
  ACTIVE: '启用',
  DISABLED: '停用',
  CLOSED: '已注销',
}
