<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { users, user } from '../api/user'
import { statusLabels, type UserAccount } from '../types/user'
const props = defineProps<{ modelValue: string | null }>()
const emit = defineEmits<{
  'update:modelValue': [value: string | null]
  selected: [value: UserAccount | undefined]
}>()
const items = ref<UserAccount[]>([]),
  selected = ref<UserAccount>(),
  keyword = ref(''),
  pageNum = ref(1),
  more = ref(false),
  loading = ref(false),
  error = ref('')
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
watch(
  () => props.modelValue,
  async (id) => {
    if (!id) {
      selected.value = undefined
      return
    }
    try {
      const value = await user(id)
      if (id === props.modelValue) selected.value = value
    } catch (e) {
      error.value = e instanceof Error ? e.message : '负责人回显失败'
    }
  },
  { immediate: true },
)
onMounted(() => load())

function select(value: string) {
  emit('update:modelValue', value || null)
  emit('selected', items.value.find((item) => item.id === value))
}
</script>
<template>
  <div class="selector">
    <el-select
      :model-value="modelValue"
      clearable
      filterable
      remote
      :remote-method="load"
      :loading="loading"
      placeholder="请选择启用用户"
      @update:model-value="select"
      ><el-option
        v-if="selected && !items.some((x) => x.id === selected?.id)"
        :value="selected.id"
        :label="`${selected.displayName} · ${selected.username}`"
        :disabled="selected.status !== 'ACTIVE'"
      /><el-option
        v-for="item in items"
        :key="item.id"
        :value="item.id"
        :label="`${item.displayName} · ${item.username}`"
      >
        {{ item.displayName }} · {{ item.username }} · {{ item.institutionName }}
        <template v-if="item.departmentName"> / {{ item.departmentName }}</template>
        · {{ statusLabels[item.status] }}
      </el-option><template #footer
        ><el-button v-if="more" text :loading="loading" @click="load(keyword, true)"
          >加载更多用户</el-button
        ></template
      ></el-select
    ><small v-if="error" class="field-error" role="alert">{{ error }}</small>
  </div>
</template>
