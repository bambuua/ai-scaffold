import { request } from '../../shared/http/client'
import type { InspectorLog } from '../../shared/ui/workbench-inspector'

/** 保持检查器日志与审计列表使用同一中文动作目录。 */
export async function inspectorAudit(objectId: string): Promise<InspectorLog[]> {
  const query = new URLSearchParams({ objectId, pageSize: '20' })
  const { items, actionLabels } = await request<{
    items: InspectorLog[]
    actionLabels: Record<string, string>
  }>('/api/v1/audit-logs?' + query)
  return items.map((item) => ({
    ...item,
    action: actionLabels[item.id] || '未登记说明的操作',
  }))
}
