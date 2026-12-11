<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { options, organizationById } from '../api/organization'
import type { Kind, Organization } from '../types/organization'
const props = defineProps<{
  modelValue: string | null
  kind: Kind
  institutionId?: string
  excludeId?: string
  disabled?: boolean
  placeholder?: string
}>()
const emit = defineEmits<{ 'update:modelValue': [value: string | null] }>()
interface TreeOption extends Organization {
  label: string
  disabled: boolean
  isLeaf: boolean
  children?: TreeOption[]
}
interface LazyNode {
  level: number
  data: TreeOption
}
const data = ref<TreeOption[]>([]),
  cache = ref(new Map<string, Organization>()),
  expanded = ref<string[]>([]),
  keyword = ref(''),
  error = ref(''),
  loading = ref(false),
  context = ref(0),
  nextPage = ref(1),
  hasMore = ref(false)
let sequence = 0
const cacheData = computed(() => [...cache.value.values()].map(toNode))
/** 停用节点仍展示以保留层级；自身及后代不可作为新的上级。 */
function toNode(item: Organization): TreeOption {
  return {
    ...item,
    label: `${item.name} · ${item.code}`,
    isLeaf: item.childCount === 0,
    disabled:
      item.status !== 'ACTIVE' ||
      item.id === props.excludeId ||
      (!!props.excludeId && item.path.includes(props.excludeId)),
  }
}
/** 按层加载全部同级分页，避免超过100个兄弟节点后静默丢失候选。 */
async function level(parentId: string): Promise<TreeOption[]> {
  const items: Organization[] = []
  for (let pageNum = 1; ; pageNum++) {
    const page = await options(props.kind, {
      institutionId: props.institutionId,
      parentId,
      activeOnly: false,
      pageNum,
    })
    items.push(...page.items)
    if (items.length >= page.total || !page.items.length) break
  }
  return items.map(toNode)
}
/** 搜索树直接使用已补齐的路径，普通浏览仅在展开时请求下一层。 */
async function load(node: LazyNode, resolve: (nodes: TreeOption[]) => void) {
  if (keyword.value) {
    resolve(node.level === 0 ? data.value : node.data.children || [])
    return
  }
  const epoch = context.value
  try {
    const nodes = await level(node.level === 0 ? 'ROOT' : node.data.id)
    if (epoch !== context.value) {
      resolve([])
      return
    }
    nodes.forEach((item) => cache.value.set(item.id, item))
    resolve(nodes)
  } catch (e) {
    if (epoch === context.value) error.value = e instanceof Error ? e.message : '树节点加载失败'
    resolve([])
  }
}
/** 保留搜索命中的祖先节点，避免扁平结果掩盖实际层级；分批补齐避免请求洪峰。 */
async function search(value: string, append = false) {
  const current = ++sequence
  keyword.value = value.trim()
  loading.value = true
  error.value = ''
  try {
    if (!keyword.value) {
      const roots = await level('ROOT')
      if (current !== sequence) return
      roots.forEach((item) => cache.value.set(item.id, item))
      data.value = roots
      expanded.value = cache.value.get(props.modelValue || '')?.path.slice(0, -1) || []
      hasMore.value = false
      return
    }
    const page = await options(props.kind, {
      institutionId: props.institutionId,
      keyword: keyword.value,
      activeOnly: false,
      pageNum: append ? nextPage.value : 1,
    })
    const records = new Map<string, Organization>(
      append ? flatten(data.value).map((x) => [x.id, x]) : [],
    )
    page.items.forEach((item) => records.set(item.id, item))
    const missing = [...new Set(page.items.flatMap((x) => x.path))].filter((id) => !records.has(id))
    for (let index = 0; index < missing.length; index += 8) {
      const ancestors = await Promise.all(
        missing
          .slice(index, index + 8)
          .map((id) => cache.value.get(id) || organizationById(props.kind, id)),
      )
      ancestors.forEach((item) => records.set(item.id, item))
    }
    if (current !== sequence) return
    const nodes = new Map(
      [...records.values()].map((item) => [
        item.id,
        { ...toNode(item), children: [] as TreeOption[] },
      ]),
    )
    const roots: TreeOption[] = []
    nodes.forEach((node) => {
      cache.value.set(node.id, node)
      const parent = node.parentId ? nodes.get(node.parentId) : undefined
      if (parent) parent.children.push(node)
      else roots.push(node)
    })
    nodes.forEach((node) => {
      node.isLeaf = node.children.length === 0
    })
    expanded.value = [...nodes.values()].filter((x) => x.children.length).map((x) => x.id)
    data.value = roots
    nextPage.value = page.pageNum + 1
    hasMore.value = page.pageNum * page.pageSize < page.total
  } catch (e) {
    if (current === sequence) error.value = e instanceof Error ? e.message : '候选加载失败'
  } finally {
    if (current === sequence) loading.value = false
  }
}
function flatten(nodes: TreeOption[]): TreeOption[] {
  return nodes.flatMap((node) => [node, ...flatten(node.children || [])])
}
/** 归属变化先清理旧树，防止旧标签或旧展开路径进入新机构。 */
watch(
  () => [props.kind, props.institutionId],
  () => {
    sequence++
    context.value++
    cache.value.clear()
    data.value = []
    keyword.value = ''
    expanded.value = []
    hasMore.value = false
    loading.value = false
    error.value = ''
  },
)
/** 当前值可能不在首层，单独补齐标签及默认展开路径，禁止自动更改用户选择。 */
watch(
  () => [props.kind, props.institutionId, props.modelValue] as const,
  async () => {
    const epoch = context.value,
      id = props.modelValue
    if (!id) return
    try {
      const item = cache.value.get(id) || (await organizationById(props.kind, id))
      if (epoch !== context.value || id !== props.modelValue) return
      cache.value.set(item.id, item)
      expanded.value = item.path.slice(0, -1)
    } catch (e) {
      if (epoch === context.value && id === props.modelValue)
        error.value = e instanceof Error ? e.message : '已选节点加载失败'
    }
  },
  { immediate: true },
)
</script>
<template>
  <div class="selector">
    <el-tree-select
      :key="context"
      :model-value="modelValue"
      :disabled="disabled"
      node-key="id"
      :data="data"
      :cache-data="cacheData"
      :default-expanded-keys="expanded"
      :props="{ label: 'label', children: 'children', disabled: 'disabled', isLeaf: 'isLeaf' }"
      lazy
      :load="load"
      check-strictly
      clearable
      filterable
      :filter-method="search"
      :filter-node-method="() => true"
      :loading="loading"
      :debounce="250"
      :placeholder="placeholder || '请选择上级，留空为顶级'"
      @update:model-value="(value: string) => emit('update:modelValue', value || null)"
    >
      <template #default="{ data: node }">
        <span
          ><span>{{ node.name }}</span>
          <small class="muted"
            >{{ node.code }}{{ node.status !== 'ACTIVE' ? ' · 停用' : '' }}</small
          ></span
        >
      </template>
      <template #footer
        ><el-button v-if="hasMore" text :loading="loading" @click="search(keyword, true)"
          >加载更多匹配项</el-button
        ></template
      >
    </el-tree-select>
    <small v-if="error" role="alert" class="field-error">{{ error }}</small>
  </div>
</template>
