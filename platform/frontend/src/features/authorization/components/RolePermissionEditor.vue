<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import StateBanner from '../../../shared/ui/StateBanner.vue'
import { readResourceGrants, saveResourceGrants } from '../resource-api'
import type { ResourceGrants, ApiResource } from '../resource-api'
import type { MenuNode } from '../types'

const props = defineProps<{ roleId: string; editable: boolean }>()
const data = ref<ResourceGrants>(),
  menuIds = ref<string[]>([]),
  buttonIds = ref<string[]>([]),
  apiIds = ref<string[]>([])
const selectedNode = ref<TreeNode>(),
  allApis = ref(false),
  keyword = ref(''),
  selectedModule = ref<string | null>(),
  reason = ref(''),
  error = ref(''),
  busy = ref(false)
const preview = ref(false),
  copyDialog = ref(false),
  copyIds = ref<string[]>([])
interface TreeNode {
  id: string
  name: string
  type: MenuNode['type']
  children: TreeNode[]
}
/** 树只用于定位；勾选严格独立，不级联父节点、后代或接口。 */
const tree = computed(() => {
  const nodes = data.value?.nodes || []
  const build = (parent: string | null): TreeNode[] =>
    nodes
      .filter((n) => n.parentId === parent)
      .map((n) => ({
        id: n.id,
        name: n.name + (n.type === 'BUTTON' ? '（按钮）' : ''),
        type: n.type,
        children: build(n.id),
      }))
  return build(null)
})
const pointsByCode = computed(() => new Map(data.value?.points.map((point) => [point.code, point])))
const moduleLabels: Record<string, string> = {
  organization: '组织管理',
  user: '用户管理',
  security: '认证管理',
  authorization: '菜单与角色',
}
const modules = computed(() =>
  [
    ...new Set(
      (data.value?.apis || [])
        .map((api) => pointsByCode.value.get(api.permissionCode)?.module)
        .filter((module): module is string => !!module),
    ),
  ].sort(),
)
const apis = computed(() =>
  (data.value?.apis || []).filter(
    (a) =>
      (!selectedNode.value ||
        allApis.value ||
        (data.value?.bindings[selectedNode.value.id] || []).includes(a.id)) &&
      (!selectedModule.value ||
        pointsByCode.value.get(a.permissionCode)?.module === selectedModule.value) &&
      (!keyword.value.trim() ||
        (a.name + a.method + a.path).toLowerCase().includes(keyword.value.trim().toLowerCase())),
  ),
)
const copyCandidates = computed(() => {
  const linked = new Set(
    [...menuIds.value, ...buttonIds.value].flatMap((id) => data.value?.bindings[id] || []),
  )
  return (data.value?.apis || []).filter((a) => linked.has(a.id) && !apiIds.value.includes(a.id))
})
function selectable(a: ApiResource) {
  return a.enabled
}
function methodClass(method: string) {
  const m = method.toUpperCase()
  if (m === 'GET') return 'is-get'
  if (m === 'POST') return 'is-post'
  if (m === 'PATCH' || m === 'PUT') return 'is-patch'
  if (m === 'DELETE') return 'is-delete'
  return ''
}
const selectableIds = computed(() => apis.value.filter(selectable).map((api) => api.id))
const selectedResultCount = computed(() => {
  const selected = new Set(apiIds.value)
  return selectableIds.value.filter((id) => selected.has(id)).length
})
/** 批量操作仅修改当前筛选结果中的可授权接口。 */
function selectResults() {
  apiIds.value = [...new Set([...apiIds.value, ...selectableIds.value])]
}
function clearResults() {
  const results = new Set(selectableIds.value)
  apiIds.value = apiIds.value.filter((id) => !results.has(id))
}
function checkMenu(_node: TreeNode, state: { checkedKeys: string[] }) {
  const checked = new Set(state.checkedKeys)
  const nodes = data.value?.nodes.filter((n) => checked.has(n.id)) || []
  menuIds.value = nodes.filter((n) => n.type !== 'BUTTON').map((n) => n.id)
  buttonIds.value = nodes.filter((n) => n.type === 'BUTTON').map((n) => n.id)
}
function openCopy() {
  copyIds.value = []
  copyDialog.value = true
}
function applyCopy() {
  apiIds.value = [...new Set([...apiIds.value, ...copyIds.value])]
  copyDialog.value = false
}
async function load() {
  busy.value = true
  error.value = ''
  try {
    data.value = await readResourceGrants(props.roleId)
    menuIds.value = [...data.value.menuIds]
    buttonIds.value = [...data.value.buttonIds]
    apiIds.value = [...data.value.apiIds]
  } catch (e) {
    error.value = e instanceof Error ? e.message : '授权读取失败'
  } finally {
    busy.value = false
  }
}
function prepare() {
  if (reason.value.trim().length < 2) {
    error.value = '请填写2—200字授权原因'
    return
  }
  preview.value = true
}
function diff(next: string[], previous: string[] | undefined) {
  return {
    added: next.filter((id) => !previous?.includes(id)).length,
    removed: (previous || []).filter((id) => !next.includes(id)).length,
  }
}
/** 保存完整独立集合；关联变化或取消勾选均不隐式修改接口草稿。 */
async function save() {
  if (!data.value) return
  busy.value = true
  error.value = ''
  try {
    await saveResourceGrants(props.roleId, data.value.authRevision, {
      menuIds: menuIds.value,
      buttonIds: buttonIds.value,
      apiIds: apiIds.value,
      menuRevision: data.value.menuRevision,
      reason: reason.value.trim(),
    })

    preview.value = false
    ElMessage.success('三类授权已分别保存')
    await load()
    window.dispatchEvent(new Event('navigation-changed'))
  } catch (e) {
    error.value = e instanceof Error ? e.message : '保存失败，草稿已保留'
  } finally {
    busy.value = false
  }
}
onMounted(load)
</script>

<template>
  <section v-loading="busy" class="role-grant-root">
    <StateBanner
      type="info"
      message="菜单决定入口，按钮决定操作展示，接口决定请求权限。三类分别勾选；接口执行仍校验业务和数据范围。"
    />
    <StateBanner v-if="!editable" type="warning" message="内置角色只读，不能修改其受保护授权。" />
    <div class="grant-summary-bar">
      <div class="grant-stat-pills">
        <span class="grant-stat-pill">菜单 <strong>{{ menuIds.length }}</strong> 项</span>
        <span class="grant-stat-pill">按钮 <strong>{{ buttonIds.length }}</strong> 项</span>
        <span class="grant-stat-pill is-brand">接口 <strong>{{ apiIds.length }}</strong> 项</span>
      </div>
      <el-button v-if="editable" size="small" @click="openCopy">
        可选：复制已选菜单 / 按钮关联接口
      </el-button>
    </div>

    <div class="grant-workspace">
      <section class="grant-card">
        <header class="grant-card-head">
          <h3>菜单与按钮</h3>
          <span class="grant-card-hint">独立勾选，不级联</span>
        </header>
        <div class="grant-tree-wrap">
          <el-tree
            v-if="data"
            :key="data.authRevision"
            :data="tree"
            node-key="id"
            :indent="16"
            :props="{ label: 'name', disabled: () => !editable }"
            show-checkbox
            check-strictly
            highlight-current
            :default-checked-keys="[...menuIds, ...buttonIds]"
            @check="checkMenu"
            @node-click="selectedNode = $event"
          >
            <template #default="{ data: node }">
              <span class="grant-tree-node">
                <span class="grant-tree-label">{{ node.name }}</span>
                <el-tag
                  v-if="node.type === 'BUTTON'"
                  type="warning"
                  size="small"
                  effect="plain"
                  >按钮</el-tag
                >
                <el-tag
                  v-else-if="node.type === 'PAGE'"
                  type="primary"
                  size="small"
                  effect="plain"
                  >页面</el-tag
                >
              </span>
            </template>
          </el-tree>
        </div>
      </section>

      <section class="grant-card">
        <header class="grant-card-head">
          <h3>接口授权</h3>
          <span class="grant-card-hint">
            {{ selectedNode ? selectedNode.name + ' · 关联接口' : '全部接口' }}
          </span>
        </header>
        <div class="api-toolbar">
          <el-input
            v-model="keyword"
            clearable
            class="api-search"
            placeholder="搜索接口名称、方法或路径"
            aria-label="筛选接口"
          />
          <el-select
            v-model="selectedModule"
            clearable
            class="api-module"
            placeholder="全部模块"
            aria-label="接口所属模块"
          >
            <el-option
              v-for="module in modules"
              :key="module"
              :value="module"
              :label="moduleLabels[module] || module"
            />
          </el-select>
          <el-checkbox v-if="selectedNode" v-model="allApis">显示全部接口</el-checkbox>
        </div>
        <div v-if="editable" class="api-bulk">
          <div class="api-bulk-actions">
            <el-button
              size="small"
              :disabled="selectedResultCount === selectableIds.length"
              @click="selectResults"
              >全选当前结果</el-button
            >
            <el-button size="small" :disabled="!selectedResultCount" @click="clearResults"
              >取消当前结果</el-button
            >
          </div>
          <small class="api-bulk-count tabular-num">
            当前结果已选 {{ selectedResultCount }} / {{ selectableIds.length }} 个可授权接口
          </small>
        </div>
        <el-empty v-if="!apis.length" description="暂无匹配接口" :image-size="56" />
        <el-checkbox-group v-else v-model="apiIds" class="grant-list" :disabled="!editable">
          <el-checkbox
            v-for="a in apis"
            :key="a.id"
            :value="a.id"
            :disabled="!selectable(a) && !apiIds.includes(a.id)"
          >
            <div class="api-item-row">
              <div class="api-item-title">
                <span>{{ a.name }}</span>
                <el-tag v-if="!selectable(a)" type="info" size="small" effect="plain">已停用</el-tag>
              </div>
              <div class="api-item-meta">
                <span class="http-method" :class="methodClass(a.method)">{{ a.method }}</span>
                <code class="api-item-path">{{ a.path }}</code>
              </div>
            </div>
          </el-checkbox>
        </el-checkbox-group>
      </section>
    </div>

    <StateBanner :message="error" />
    <el-form v-if="editable" label-position="top" class="grant-footer-card">
      <el-form-item label="授权变更原因" required>
        <el-input
          v-model="reason"
          :maxlength="200"
          show-word-limit
          placeholder="请填写2—200字变更原因"
        />
      </el-form-item>
      <div class="grant-submit-row">
        <el-button type="primary" :disabled="!data" @click="prepare">预览并保存授权</el-button>
      </div>
    </el-form>

    <el-dialog
      v-model="copyDialog"
      title="选择本次复制的接口"
      append-to-body
      width="min(820px,94vw)"
    >
      <p class="muted" style="margin-top: 0">
        默认不选。仅追加本次勾选接口，之后可在接口授权页独立增删；取消不会修改草稿。
      </p>
      <el-checkbox-group v-model="copyIds" class="grant-list">
        <el-checkbox
          v-for="a in copyCandidates"
          :key="a.id"
          :value="a.id"
          :disabled="!selectable(a)"
        >
          <div class="api-item-row">
            <div class="api-item-title">{{ a.name }}</div>
            <div class="api-item-meta">
              <span class="http-method" :class="methodClass(a.method)">{{ a.method }}</span>
              <code class="api-item-path">{{ a.path }}</code>
            </div>
          </div>
        </el-checkbox>
      </el-checkbox-group>
      <el-empty v-if="!copyCandidates.length" description="没有尚未授予的关联接口" />
      <template #footer>
        <el-button @click="copyDialog = false">取消</el-button>
        <el-button type="primary" @click="applyCopy">追加所选接口到草稿</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="preview" title="确认三类授权差异" append-to-body width="min(520px, 94vw)">
      <div class="diff-summary-grid">
        <div class="diff-summary-item">
          <span>菜单</span>
          <strong>
            新增 {{ diff(menuIds, data?.menuIds).added }}，移除
            {{ diff(menuIds, data?.menuIds).removed }}
          </strong>
        </div>
        <div class="diff-summary-item">
          <span>按钮</span>
          <strong>
            新增 {{ diff(buttonIds, data?.buttonIds).added }}，移除
            {{ diff(buttonIds, data?.buttonIds).removed }}
          </strong>
        </div>
        <div class="diff-summary-item">
          <span>接口</span>
          <strong>
            新增 {{ diff(apiIds, data?.apiIds).added }}，移除
            {{ diff(apiIds, data?.apiIds).removed }}
          </strong>
        </div>
      </div>
      <p class="muted" style="margin: 12px 0 0; font-size: 13px">
        菜单和按钮的取消不会自动撤销接口；请确认上方接口差异符合预期。
      </p>
      <StateBanner :message="error" />
      <template #footer>
        <el-button @click="preview = false">返回修改</el-button>
        <el-button type="primary" @click="save">确认保存</el-button>
      </template>
    </el-dialog>
  </section>
</template>

<style scoped>
.role-grant-root {
  display: grid;
  gap: 14px;
}
.grant-summary-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
}
.grant-stat-pills {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}
.grant-stat-pill {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 4px 10px;
  border-radius: 999px;
  border: 1px solid var(--border);
  background: var(--workbench-subtle);
  color: var(--muted);
  font-size: 12.5px;
  font-variant-numeric: tabular-nums;
}
.grant-stat-pill strong {
  color: var(--text);
  font-weight: 700;
}
.grant-stat-pill.is-brand {
  background: var(--badge-brand-bg);
  border-color: var(--badge-brand-border);
  color: var(--badge-brand-text);
}
.grant-stat-pill.is-brand strong {
  color: var(--badge-brand-text);
}
.grant-workspace {
  display: grid;
  grid-template-columns: minmax(250px, 1fr) minmax(0, 1.8fr);
  gap: 14px;
  align-items: start;
}
.grant-card {
  background: var(--workbench-surface);
  border: 1px solid var(--border);
  border-radius: var(--workbench-radius);
  padding: 14px 16px;
  min-width: 0;
}
.grant-card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding-bottom: 10px;
  margin-bottom: 12px;
  border-bottom: 1px solid var(--weak-border);
}
.grant-card-head h3 {
  margin: 0;
  font-size: 14px;
  font-weight: 650;
  color: var(--text);
}
.grant-card-hint {
  font-size: 12px;
  color: var(--placeholder);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.grant-tree-wrap {
  max-height: 480px;
  overflow: auto;
}
.grant-tree-node {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  flex: 1;
  font-size: 13px;
}
.grant-tree-label {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.api-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
}
.api-search {
  flex: 1 1 200px;
}
.api-module {
  width: 150px;
}
.api-bulk {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px;
  padding: 8px 10px;
  margin-bottom: 10px;
  border-radius: var(--ui-control-radius);
  background: var(--workbench-subtle);
  border: 1px solid var(--weak-border);
}
.api-bulk-actions {
  display: flex;
  gap: 6px;
}
.api-bulk-count {
  color: var(--muted);
  font-size: 12px;
}
.grant-list {
  display: flex;
  flex-direction: column;
  max-height: 420px;
  overflow: auto;
  border: 1px solid var(--border);
  border-radius: var(--ui-control-radius);
}
.grant-list :deep(.el-checkbox) {
  display: flex;
  align-items: flex-start;
  min-height: 54px;
  height: auto;
  padding: 10px 12px;
  margin: 0;
  border-bottom: 1px solid var(--weak-border);
  transition: background-color 0.12s ease;
}
.grant-list :deep(.el-checkbox:last-child) {
  border-bottom: 0;
}
.grant-list :deep(.el-checkbox:hover) {
  background: var(--ui-table-hover-bg);
}
.grant-list :deep(.el-checkbox__input) {
  margin-top: 3px;
}
.grant-list :deep(.el-checkbox__label) {
  flex: 1;
  min-width: 0;
  white-space: normal;
}
.api-item-row {
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.api-item-title {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13.5px;
  font-weight: 500;
  color: var(--text);
}
.api-item-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.api-item-path {
  font-family: var(--ui-mono-family);
  font-size: 12px;
  color: var(--muted);
  overflow-wrap: anywhere;
}
.grant-footer-card {
  padding: 14px 16px;
  border: 1px solid var(--border);
  border-radius: var(--workbench-radius);
  background: var(--workbench-subtle);
}
.grant-submit-row {
  display: flex;
  justify-content: flex-end;
}
.diff-summary-grid {
  display: grid;
  gap: 8px;
}
.diff-summary-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 12px;
  border-radius: var(--ui-control-radius);
  border: 1px solid var(--border);
  background: var(--workbench-subtle);
  font-size: 13px;
}
@media (max-width: 820px) {
  .grant-workspace {
    grid-template-columns: 1fr;
  }
}
</style>
