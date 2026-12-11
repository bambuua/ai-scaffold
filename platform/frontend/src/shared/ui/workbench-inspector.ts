import { inject, type InjectionKey } from 'vue'

export interface InspectorLog {
  id: string
  action: string
  result: string
  occurredAt: string
}

export interface InspectorSelection {
  title: string
  type: string
  fields: Record<string, string | number | null | undefined>
  details?: () => void
  edit?: () => void
  logs?: () => Promise<InspectorLog[]>
}

/** 页面仅传入有权读取、允许展示及复制的字段。 */
export const inspectorKey: InjectionKey<(selection: InspectorSelection) => void> =
  Symbol('workbench-inspector')

export const useInspector = () => inject(inspectorKey, (selection: InspectorSelection) => selection)
