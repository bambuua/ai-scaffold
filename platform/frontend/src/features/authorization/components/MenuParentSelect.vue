<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { menuChildren, menuPage, menuDetail } from '../api'
import type { MenuNode, MenuType } from '../types'
import StateBanner from '../../../shared/ui/StateBanner.vue'
interface Option {
  id: string
  name: string
  leaf: boolean
  disabled: boolean
  blocked: boolean
  children?: Option[]
}
const props = defineProps<{ modelValue: string | null; type: MenuType; excludeId?: string }>()
const emit = defineEmits<{ 'update:modelValue': [value: string | null] }>()
const tree = ref<Option[]>([]),
  cache = ref<Option[]>([]),
  error = ref(''),
  searching = ref(false)
const known = new Map<string, MenuNode>()
const selected = ref(props.modelValue || '')
function selectValue(value: string | null) {
  emit('update:modelValue', value || null)
}
watch(
  () => props.modelValue,
  (value) => {
    selected.value = value || ''
    void cacheCurrent()
  },
)
function option(n: MenuNode, blocked = false): Option {
  const pathBlocked = blocked || !n.effectiveEnabled || n.id === props.excludeId
  return {
    id: n.id,
    name: n.name,
    leaf: !n.hasChildren,
    blocked: pathBlocked,
    disabled: pathBlocked || (props.type === 'BUTTON' ? n.type !== 'PAGE' : n.type !== 'DIRECTORY'),
  }
}
async function cacheCurrent() {
  if (!props.modelValue) return
  try {
    const n = await menuDetail(props.modelValue)
    cache.value = [option(n)]
  } catch (e) {
    error.value = e instanceof Error ? e.message : '上级回显失败'
  }
}
/** Element Plus按层加载；每一层超100时继续读取后页。 */
async function load(node: { level: number; data?: Option }, resolve: (rows: Option[]) => void) {
  try {
    error.value = ''
    const rows = await menuChildren(node.level === 0 ? null : node.data!.id)
    rows.forEach((n) => known.set(n.id, n))
    const options = rows.map((n) => option(n, node.data?.blocked))
    resolve(
      node.level === 0 && props.type !== 'BUTTON'
        ? [{ id: '', name: '根目录', leaf: true, disabled: false, blocked: false }, ...options]
        : options,
    )
  } catch (e) {
    error.value = e instanceof Error ? e.message : '候选加载失败'
    resolve([])
  }
}
let generation = 0
/** 搜索后补齐祖先节点，使命中菜单保持完整路径。 */
async function search(keyword: string) {
  const version = ++generation
  if (!keyword.trim()) {
    try {
      const rows = (await menuChildren(null)).map((n) => option(n))
      if (version !== generation) return
      searching.value = false
      tree.value =
        props.type === 'BUTTON'
          ? rows
          : [{ id: '', name: '根目录', leaf: true, disabled: false, blocked: false }, ...rows]
      error.value = ''
    } catch (e) {
      error.value = e instanceof Error ? e.message : '候选加载失败，请重新搜索'
    }
    return
  }
  try {
    const hits: MenuNode[] = []
    for (let pageNum = 1; ; pageNum++) {
      const p = await menuPage({ searchMode: 'GLOBAL', keyword, pageNum, pageSize: 100 })
      hits.push(...p.items)
      if (hits.length >= p.total || !p.items.length) break
    }
    const nodes = new Map<string, MenuNode>()
    for (const hit of hits) {
      nodes.set(hit.id, hit)
      let parent = hit.parentId
      while (parent && !nodes.has(parent)) {
        const n = known.get(parent) || (await menuDetail(parent))
        nodes.set(n.id, n)
        parent = n.parentId
      }
    }
    if (version !== generation) return
    function build(parent: string | null, blocked = false): Option[] {
      return [...nodes.values()]
        .filter((n) => n.parentId === parent)
        .map((n) => {
          const o = option(n, blocked)
          o.children = build(n.id, o.blocked)
          o.leaf = o.children.length === 0
          return o
        })
    }
    tree.value = build(null)
    searching.value = true
    error.value = ''
  } catch (e) {
    error.value = e instanceof Error ? e.message : '搜索失败'
  }
}
onMounted(cacheCurrent)
</script>
<template>
  <div class="parent-select">
    <el-tree-select
      v-model="selected"
      :data="tree"
      :cache-data="cache"
      node-key="id"
      :props="{ label: 'name', children: 'children', isLeaf: 'leaf', disabled: 'disabled' }"
      :lazy="!searching"
      :load="load"
      check-strictly
      filterable
      :filter-method="search"
      :render-after-expand="false"
      placeholder="按树形选择上级，可搜索名称"
      @change="selectValue"
    />
    <p class="field-hint">仅可选择合法类型及启用的上级；自身和全部下级不可选。</p>
    <StateBanner :message="error" />
  </div>
</template>
<style scoped>
.parent-select {
  width: 100%;
}
.parent-select :deep(.el-select) {
  width: 100%;
}
.field-hint {
  font-size: 13px;
  color: var(--el-text-color-regular);
  line-height: 1.6;
  margin: 6px 0 0;
}
</style>
