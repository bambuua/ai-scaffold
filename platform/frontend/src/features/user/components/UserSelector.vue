<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { users, user } from '../api/user'
import { statusLabels, type UserAccount } from '../types/user'
const props = defineProps<{ modelValue?: string | null; selectedIds?: string[] }>()
const emit = defineEmits<{
  'update:modelValue': [value: string | null]
  'update:selectedIds': [value: string[]]
  selected: [value: UserAccount | undefined]
}>()
const items = ref<UserAccount[]>([]),
  selected = ref<UserAccount[]>([]),
  keyword = ref(''),
  pageNum = ref(1),
  more = ref(false),
  loading = ref(false),
  error = ref('')
const pickedIds = computed(() => props.selectedIds ?? (props.modelValue ? [props.modelValue] : []))
const pinned = computed(() =>
  selected.value.filter((account) => !items.value.some((item) => item.id === account.id)),
)
let sequence = 0
/** 候选仅启用用户，分页补充；保留已选停用用户的历史显示。 */
async function load(value = '', append = false) {
  const seq = ++sequence
  keyword.value = value
  loading.value = true
  error.value = ''
  try {
    const page = await users({
      status: 'ACTIVE',
      keyword: value,
      pageNum: append ? pageNum.value : 1,
      pageSize: 100,
    })
    if (seq !== sequence) return
    items.value = append ? [...items.value, ...page.items] : page.items
    pageNum.value = page.pageNum + 1
    more.value = page.pageNum * page.pageSize < page.total
  } catch (e) {
    if (seq === sequence) error.value = e instanceof Error ? e.message : '候选加载失败'
  } finally {
    if (seq === sequence) loading.value = false
  }
}
/** 搜索和翻页时保留已选账号的标签，并为外部回填补齐账号信息。 */
watch(
  pickedIds,
  async (ids) => {
    const known = new Map(
      [...selected.value, ...items.value].map((account) => [account.id, account]),
    )
    try {
      const resolved = await Promise.all(ids.map((id) => known.get(id) ?? user(id)))
      if (ids === pickedIds.value) selected.value = resolved
    } catch (e) {
      if (ids === pickedIds.value) error.value = e instanceof Error ? e.message : '已选用户回显失败'
    }
  },
  { immediate: true },
)
onMounted(() => load())

function select(value: string | string[] | undefined) {
  if (props.selectedIds !== undefined) {
    emit('update:selectedIds', Array.isArray(value) ? value : [])
    return
  }
  const id = typeof value === 'string' ? value : ''
  emit('update:modelValue', id || null)
  emit(
    'selected',
    items.value.find((item) => item.id === id),
  )
}
</script>
<template>
  <div class="selector">
    <el-select
      :model-value="selectedIds ?? modelValue"
      :multiple="selectedIds !== undefined"
      collapse-tags
      collapse-tags-tooltip
      clearable
      filterable
      remote
      :remote-method="load"
      :loading="loading"
      :placeholder="selectedIds === undefined ? '请选择启用用户' : '请选择一个或多个启用用户'"
      @update:model-value="select"
      ><el-option
        v-for="account in pinned"
        :key="account.id"
        :value="account.id"
        :label="`${account.displayName} · ${account.username}`"
        :disabled="account.status !== 'ACTIVE'"
      /><el-option
        v-for="item in items"
        :key="item.id"
        :value="item.id"
        :label="`${item.displayName} · ${item.username}`"
      >
        {{ item.displayName }} · {{ item.username }} · {{ item.institutionName }}
        <template v-if="item.departmentName"> / {{ item.departmentName }}</template>
        · {{ statusLabels[item.status] }} </el-option
      ><template #footer
        ><el-button v-if="more" text :loading="loading" @click="load(keyword, true)"
          >加载更多用户</el-button
        ></template
      ></el-select
    ><small v-if="error" class="field-error" role="alert">{{ error }}</small>
  </div>
</template>

<style scoped>
.selector {
  width: 100%;
  min-width: 0;
}
.selector :deep(.el-select) {
  width: 100%;
}
</style>
