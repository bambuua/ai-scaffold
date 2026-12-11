import { reactive, ref } from 'vue'
import { list } from '../api/organization'
import type { Kind, Organization } from '../types/organization'
/** 管理页码、总数和筛选；请求序号防止旧请求覆盖最新列表。 */
export function useOrganizationList() {
  const rows = ref<Organization[]>([]),
    loading = ref(false),
    error = ref('')
  const pageNum = ref(1),
    pageSize = ref(20),
    total = ref(0)
  const filter = reactive({ keyword: '', status: '', type: '', includeSubInstitutions: true })
  let sequence = 0
  async function load(kind: Kind, institution?: string, reset = false) {
    if (reset) pageNum.value = 1
    const seq = ++sequence
    loading.value = true
    error.value = ''
    try {
      const page = await list(kind, {
        institutionId: kind === 'DEPARTMENT' ? institution : undefined,
        includeSubInstitutions: filter.includeSubInstitutions,
        parentId: kind === 'INSTITUTION' ? institution : undefined,
        keyword: filter.keyword || undefined,
        status: filter.status || undefined,
        type: filter.type || undefined,
        pageNum: pageNum.value,
        pageSize: pageSize.value,
      })
      if (seq === sequence) {
        rows.value = page.items
        total.value = page.total
      }
    } catch (e) {
      if (seq === sequence) {
        error.value = e instanceof Error ? e.message : '加载失败'
        rows.value = []
        total.value = 0
      }
    } finally {
      if (seq === sequence) loading.value = false
    }
  }
  return { rows, loading, error, pageNum, pageSize, total, filter, load }
}
