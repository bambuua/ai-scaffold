<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { Search } from '@element-plus/icons-vue'
import StateBanner from '../../../shared/ui/StateBanner.vue'
import { list } from '../api/organization'
import { access } from '../../authorization/composables/useAccess'
import type { Organization } from '../types/organization'

const emit = defineEmits<{ select: [item: Organization | null] }>()
const error = ref('')
const keyword = ref('')
interface VisibleNode extends Organization {
  children: VisibleNode[]
}
const visibleRoots = ref<VisibleNode[]>([])
const loadingVisible = ref(false)
const visibleTreeRef = ref<{ filter: (val: string) => void }>()

const searchResults = ref<Organization[]>([])
const searching = ref(false)
let searchTimer: ReturnType<typeof setTimeout> | undefined
let searchSeq = 0

interface TreeNode {
  level: number
  data?: Organization
}

/** 按层加载机构；同级多页逐页取回，不静默截断一百条以上的子节点。 */
async function load(node: TreeNode, resolve: (rows: Organization[]) => void) {
  error.value = ''
  try {
    const rows: Organization[] = []
    let pageNum = 1
    let total = 0
    do {
      const page = await list('INSTITUTION', {
        parentId: node.level === 0 ? 'ROOT' : node.data?.id,
        pageSize: 100,
        includeSubInstitutions: false,
        pageNum,
      })
      rows.push(...page.items)
      total = page.total
      pageNum++
    } while (rows.length < total)
    resolve(rows)
  } catch (e) {
    error.value = e instanceof Error ? e.message : '机构树加载失败'
    resolve([])
  }
}

/** 仅用已授权列表重建层级。不可见的父节点不会成为目录节点。 */
async function loadVisibleTree() {
  loadingVisible.value = true
  try {
    const nodes = new Map<string, VisibleNode>()
    for (let pageNum = 1; ; pageNum++) {
      const page = await list('INSTITUTION', { pageNum, pageSize: 100 })
      for (const row of page.items) nodes.set(row.id, { ...row, children: [] })
      if (!page.items.length || pageNum * page.pageSize >= page.total) break
    }
    const roots: VisibleNode[] = []
    for (const node of nodes.values()) {
      const parent = node.parentId ? nodes.get(node.parentId) : undefined
      if (parent) parent.children.push(node)
      else roots.push(node)
    }
    visibleRoots.value = roots
  } catch (e) {
    error.value = e instanceof Error ? e.message : '机构目录加载失败'
  } finally {
    loadingVisible.value = false
  }
}

function filterVisibleNode(value: string, data: Record<string, unknown>) {
  const q = value.trim().toLowerCase()
  if (!q) return true
  const name = String(data.name || '').toLowerCase()
  const code = String(data.code || '').toLowerCase()
  return name.includes(q) || code.includes(q)
}

async function runBootstrapSearch(q: string) {
  const seq = ++searchSeq
  searching.value = true
  error.value = ''
  try {
    const page = await list('INSTITUTION', {
      keyword: q,
      pageNum: 1,
      pageSize: 100,
    })
    if (seq === searchSeq) {
      searchResults.value = page.items
    }
  } catch (e) {
    if (seq === searchSeq) {
      error.value = e instanceof Error ? e.message : '机构检索失败'
    }
  } finally {
    if (seq === searchSeq) {
      searching.value = false
    }
  }
}

watch(keyword, (val) => {
  const q = val.trim()
  if (!access.value.bootstrap) {
    visibleTreeRef.value?.filter(q)
    return
  }
  if (searchTimer) clearTimeout(searchTimer)
  if (!q) {
    searchSeq++
    searchResults.value = []
    searching.value = false
    return
  }
  searchTimer = setTimeout(() => {
    void runBootstrapSearch(q)
  }, 250)
})

function resetSelection() {
  keyword.value = ''
  emit('select', null)
}

onMounted(() => {
  if (!access.value.bootstrap) void loadVisibleTree()
})

onBeforeUnmount(() => {
  if (searchTimer) clearTimeout(searchTimer)
})
</script>

<template>
  <div class="tree-heading">
    <span>机构目录</span>
    <el-button link type="primary" size="small" @click="resetSelection">全部</el-button>
  </div>
  <div class="tree-search-wrap">
    <el-input
      v-model="keyword"
      size="small"
      clearable
      :prefix-icon="Search"
      placeholder="检索机构名称或编码"
      aria-label="检索机构名称或编码"
    />
  </div>
  <StateBanner :message="error" />
  <el-tree
    v-if="access.bootstrap && keyword.trim()"
    v-loading="searching"
    class="institution-tree"
    :indent="16"
    node-key="id"
    :data="searchResults"
    :props="{ label: 'name' }"
    empty-text="未找到匹配的机构"
    highlight-current
    :expand-on-click-node="false"
    @node-click="(item: Organization) => emit('select', item)"
  >
    <template #default="{ data }">
      <span class="tree-item">
        <span
          class="tree-dot"
          :class="data.status === 'DISABLED' ? 'is-disabled' : 'is-active'"
          aria-hidden="true"
        />
        <span class="tree-name" :title="`${data.name} (${data.code})`">{{ data.name }}</span>
        <el-tag v-if="data.status === 'DISABLED'" type="info" size="small" effect="plain"
          >停用</el-tag
        >
      </span>
    </template>
  </el-tree>
  <el-tree
    v-else-if="access.bootstrap"
    class="institution-tree"
    :indent="16"
    node-key="id"
    lazy
    :load="load"
    :props="{ label: 'name', isLeaf: (data: Organization) => data.childCount === 0 }"
    highlight-current
    :expand-on-click-node="false"
    @node-click="(item: Organization) => emit('select', item)"
  >
    <template #default="{ data }">
      <span class="tree-item">
        <span
          class="tree-dot"
          :class="data.status === 'DISABLED' ? 'is-disabled' : 'is-active'"
          aria-hidden="true"
        />
        <span class="tree-name" :title="data.name">{{ data.name }}</span>
        <span v-if="data.childCount" class="tree-count">{{ data.childCount }}</span>
        <el-tag v-if="data.status === 'DISABLED'" type="info" size="small" effect="plain"
          >停用</el-tag
        >
      </span>
    </template>
  </el-tree>
  <el-tree
    v-else
    ref="visibleTreeRef"
    v-loading="loadingVisible"
    class="institution-tree"
    :indent="16"
    node-key="id"
    :data="visibleRoots"
    :props="{ label: 'name', children: 'children' }"
    :filter-node-method="filterVisibleNode"
    empty-text="暂无可查看的机构"
    highlight-current
    :expand-on-click-node="false"
    @node-click="(item: VisibleNode) => emit('select', item)"
  >
    <template #default="{ data }">
      <span class="tree-item">
        <span
          class="tree-dot"
          :class="data.status === 'DISABLED' ? 'is-disabled' : 'is-active'"
          aria-hidden="true"
        />
        <span class="tree-name" :title="data.name">{{ data.name }}</span>
        <span v-if="data.children?.length" class="tree-count">{{ data.children.length }}</span>
        <el-tag v-if="data.status === 'DISABLED'" type="info" size="small" effect="plain"
          >停用</el-tag
        >
      </span>
    </template>
  </el-tree>
</template>

<style scoped>
.tree-search-wrap {
  margin-bottom: 10px;
}
.institution-tree {
  min-width: 0;
  overflow-x: auto;
}
.tree-item {
  display: flex;
  align-items: center;
  flex: 1 1 auto;
  min-width: 0;
  gap: 7px;
  font-size: 13px;
}
.tree-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  flex: none;
}
.tree-dot.is-active {
  background: var(--primary);
  opacity: 0.72;
}
.tree-dot.is-disabled {
  background: var(--placeholder);
  opacity: 0.55;
}
.tree-name {
  min-width: 0;
  flex: 1 1 auto;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.tree-count {
  flex: none;
  font-family: var(--ui-mono-family);
  font-size: 11px;
  line-height: 16px;
  padding: 0 6px;
  border-radius: 999px;
  background: var(--workbench-subtle);
  color: var(--placeholder);
}
.tree-item :deep(.el-tag) {
  flex: none;
}
</style>
