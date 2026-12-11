<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { list } from '../api/organization'
import { access } from '../../authorization/composables/useAccess'
import type { Organization } from '../types/organization'
const emit = defineEmits<{ select: [item: Organization | null] }>()
const error = ref('')
interface VisibleNode extends Organization {
  children: VisibleNode[]
}
const visibleRoots = ref<VisibleNode[]>([])
const loadingVisible = ref(false)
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
onMounted(() => {
  if (!access.value.bootstrap) void loadVisibleTree()
})
</script>
<template>
  <div class="tree-heading">
    <span>机构目录</span><el-button link @click="emit('select', null)">全部</el-button>
  </div>
  <el-alert v-if="error" :title="error" type="error" :closable="false" /><el-tree
    v-if="access.bootstrap"
    class="institution-tree"
    :indent="12"
    node-key="id"
    lazy
    :load="load"
    :props="{ label: 'name', isLeaf: (data: Organization) => data.childCount === 0 }"
    highlight-current
    :expand-on-click-node="false"
    @node-click="(item: Organization) => emit('select', item)"
    ><template #default="{ data }"
      ><span class="tree-item"
        ><span class="tree-name">{{ data.name }}</span
        ><el-tag v-if="data.status === 'DISABLED'" type="info" size="small">停用</el-tag></span
      ></template
    ></el-tree
  >
  <el-tree
    v-else
    class="institution-tree"
    :indent="12"
    v-loading="loadingVisible"
    node-key="id"
    :data="visibleRoots"
    :props="{ label: 'name', children: 'children' }"
    empty-text="暂无可查看的机构"
    highlight-current
    :expand-on-click-node="false"
    @node-click="(item: VisibleNode) => emit('select', item)"
  >
    <template #default="{ data }">
      <span class="tree-item">
        <span class="tree-name" :title="data.name">{{ data.name }}</span>
        <el-tag v-if="data.status === 'DISABLED'" type="info" size="small">停用</el-tag>
      </span>
    </template>
  </el-tree>
</template>
<style scoped>
.institution-tree {
  min-width: 0;
  overflow-x: auto;
  background: transparent;
  --el-tree-node-hover-bg-color: var(--workbench-subtle);
}
.institution-tree :deep(.el-tree-node__content) {
  height: auto;
  min-height: 37px;
  align-items: center;
  padding-block: 4px;
  padding-inline-end: 4px;
  border-radius: var(--ui-control-radius);
}
.tree-item {
  display: flex;
  align-items: center;
  flex: 1 1 auto;
  min-width: 0;
  gap: 6px;
  font-size: 12px;
}
.tree-name {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.tree-item :deep(.el-tag) {
  flex: none;
}
</style>
