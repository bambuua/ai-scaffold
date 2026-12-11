import { request, write, download } from '../../../shared/http/client'
import { access } from '../../authorization/composables/useAccess'
import type { Page } from '../../../shared/types/page'
import type {
  Kind,
  Organization,
  OrganizationInput,
  Filters,
  DictionaryOption,
  Impact,
  AuditEntry,
  ImportPreview,
} from '../types/organization'
export const resource = (kind: Kind) =>
  kind === 'INSTITUTION' ? '/api/v1/institutions' : '/api/v1/departments'
/** 只编码实际筛选值，避免把undefined变成服务端文本条件。 */
function parameters(values: Record<string, unknown>): string {
  const p = new URLSearchParams()
  Object.entries(values).forEach(([k, v]) => {
    if (v !== undefined && v !== null && v !== '') p.set(k, String(v))
  })
  return p.toString()
}
export const list = (kind: Kind, filters: Filters = {}) =>
  request<Page<Organization>>(`${resource(kind)}?${parameters({ ...filters })}`)
export const detail = (item: Organization) =>
  request<Organization>(`${resource(item.kind)}/${item.id}`)
export const dictionaries = () =>
  request<DictionaryOption[]>('/api/v1/organization-metadata/dictionaries')
export const capabilities = () =>
  request<{ members: boolean; resources: boolean; pendingEvents: number }>(
    '/api/v1/organization-metadata/capabilities',
  )
export const audits = (id: string) =>
  request<AuditEntry[]>(`/api/v1/organization-metadata/audits?objectId=${encodeURIComponent(id)}`)
/** 分别构建写入请求，禁止向部门发送机构专属字段或向机构发送部门归属。 */
export function create(kind: Kind, input: OrganizationInput) {
  if (kind === 'INSTITUTION') {
    const { institutionId: _institutionId, ...fields } = input
    return write<Organization>(resource(kind), fields)
  }
  const {
    shortName: _shortName,
    contactName: _contactName,
    contactPhone: _contactPhone,
    ...fields
  } = input
  return write<Organization>(resource(kind), fields)
}
export function update(item: Organization, input: OrganizationInput): Promise<Organization> {
  const { code: _code, institutionId: _institution, parentId: _parent, ...fields } = input
  if (item.kind === 'DEPARTMENT') {
    delete (fields as Partial<OrganizationInput>).shortName
    delete (fields as Partial<OrganizationInput>).contactName
    delete (fields as Partial<OrganizationInput>).contactPhone
  }
  return write<Organization>(
    `${resource(item.kind)}/${item.id}`,
    { ...fields, version: item.version },
    'PATCH',
  )
}
export const move = (item: Organization, parentId: string | null) =>
  write<Organization>(`${resource(item.kind)}/${item.id}/move`, { version: item.version, parentId })
export const state = (item: Organization, action: 'enable' | 'disable', reason?: string) =>
  write<Organization>(`${resource(item.kind)}/${item.id}/${action}`, {
    version: item.version,
    reason: reason || undefined,
  })
export const remove = (item: Organization) =>
  write<void>(`${resource(item.kind)}/${item.id}`, undefined, 'DELETE', {
    'If-Match': `"${item.version}"`,
  })
export const impact = (item: Organization, operation: string, parent?: string | null) =>
  request<Impact>(
    `/api/v1/organization-operations/${item.kind}/${item.id}/impact?${parameters({ operation, targetParentId: parent })}`,
  )
/** 树候选按层分页；状态、同机构和父节点条件显式传递。 */
export const options = (kind: Kind, filters: Filters & { activeOnly?: boolean } = {}) =>
  access.value.bootstrap
    ? request<Page<Organization>>(
        `/api/v1/organization-options?${parameters({ kind, pageSize: 100, ...filters })}`,
      )
    : scopedOptions(kind, filters)

/** 普通账号候选复用已授权的资源列表，服务端继续应用精确接口和数据范围。 */
function scopedOptions(kind: Kind, { activeOnly, ...filters }: Filters & { activeOnly?: boolean }) {
  return list(kind, {
    pageSize: 100,
    ...filters,
    status: activeOnly === false ? filters.status : 'ACTIVE',
  })
}
/** 用于回显已选节点及补齐搜索结果的祖先路径。 */
export const organizationById = (kind: Kind, id: string) =>
  request<Organization>(`${resource(kind)}/${encodeURIComponent(id)}`)
export async function previewImport(file: File): Promise<ImportPreview> {
  const form = new FormData()
  form.append('file', file)
  return request('/api/v1/organization-imports', { method: 'POST', body: form })
}
export const commitImport = (task: ImportPreview) =>
  write<ImportPreview>(`/api/v1/organization-imports/${task.id}/commit`, {
    previewToken: task.previewToken,
  })
export const exportAll = () => download('/api/v1/organization-exports', '组织结构.xlsx')
export const downloadTemplate = () =>
  download('/api/v1/organization-imports/template', '组织导入模板.xlsx')

/** 导出当前筛选的全部匹配记录，不是当前页；权限和容量由服务端重验。 */
export const exportCurrent = (kind: Kind, filters: Filters) =>
  download('/api/v1/organization-exports?' + parameters({ kind, ...filters }), '组织筛选结果.xlsx')
