<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import PageTitleBar from '../../../shared/ui/PageTitleBar.vue'
import StateBanner from '../../../shared/ui/StateBanner.vue'
import { useInspector } from '../../../shared/ui/workbench-inspector'
import { inspectorAudit } from '../../auditing/inspector'
import { displayTime } from '../../../shared/time'
import { can, canApi } from '../composables/useAccess'
import { menuAction, menuChildren, menuDetail, menuImpact, menuPage } from '../api'
import type { MenuNode } from '../types'
import { typeLabels } from '../types'
import MenuForm from '../components/MenuForm.vue'
import CatalogWorkspace from '../components/CatalogWorkspace.vue'
import MenuApiBindings from '../components/MenuApiBindings.vue'
import MenuParentSelect from '../components/MenuParentSelect.vue'

const inspect = useInspector()
const tab = ref('layout'),
  editorTab = ref('details'),
  createType = ref<'DIRECTORY' | 'PAGE' | 'BUTTON'>('DIRECTORY')

async function locate(id: string) {
  const node = await menuDetail(id)
  selectedPageId.value = null
  parent.value = node.parentId
  parentName.value = node.ancestorPath.at(-1) || '根目录'
  tab.value = 'layout'
  await load()
}
interface DirectoryRow {
  id: string
  name: string
  leaf: boolean
  type: 'DIRECTORY' | 'PAGE'
}
const rows = ref<MenuNode[]>([]),
  parent = ref<string | null>(null),
  parentName = ref('根目录')
const filters = reactive({
  keyword: '',
  type: '',
  status: '',
  searchMode: 'DIRECT',
  pageNum: 1,
  pageSize: 20,
})
const total = ref(0),
  busy = ref(false),
  error = ref(''),
  treeKey = ref(0),
  editorOpen = ref(false)
const selectedPageId = ref<string | null>(null),
  formParentId = ref<string | null>(null)
const editing = ref<MenuNode>(),
  target = ref<MenuNode>(),
  action = ref(''),
  impactText = ref(''),
  acting = ref(false)
const command = reactive({ parentId: null as string | null, reason: '' })
const commandRef = ref<FormInstance>()
const commandRules: FormRules<typeof command> = {
  reason: [
    {
      required: true,
      whitespace: true,
      min: 2,
      max: 200,
      message: '请填写2—200字的操作原因',
      trigger: 'blur',
    },
  ],
}
let queryVersion = 0

function typeTagType(type: MenuNode['type']): 'primary' | 'warning' | 'info' {
  if (type === 'PAGE') return 'primary'
  if (type === 'BUTTON') return 'warning'
  return 'info'
}

async function load() {
  const version = ++queryVersion
  busy.value = true
  error.value = ''
  try {
    const page = await menuPage({ ...filters, parentId: parent.value, layout: false })
    if (version !== queryVersion) return
    rows.value = page.items
    total.value = page.total
  } catch (e) {
    if (version === queryVersion) error.value = e instanceof Error ? e.message : '菜单加载失败'
  } finally {
    if (version === queryVersion) busy.value = false
  }
}
async function loadTree(
  node: { level: number; data?: DirectoryRow },
  resolve: (rows: DirectoryRow[]) => void,
) {
  try {
    const values = await menuChildren(node.level === 0 ? null : node.data!.id)
    resolve(
      values
        .filter((n) => n.type === 'DIRECTORY' || n.type === 'PAGE')
        .map((n) => ({
          id: n.id,
          name: n.name,
          leaf: n.type === 'PAGE' || !n.hasChildren,
          type: n.type as DirectoryRow['type'],
        })),
    )
  } catch (e) {
    error.value = e instanceof Error ? e.message : '目录加载失败'
    resolve([])
  }
}
function select(row?: DirectoryRow) {
  if (row) inspectMenu(row)
  selectedPageId.value = row?.type === 'PAGE' ? row.id : null
  parent.value = row?.id || null
  parentName.value = row?.name || '根目录'
  filters.pageNum = 1
  filters.searchMode = 'DIRECT'
  void load()
}
function inspectMenu(row: DirectoryRow) {
  inspect({
    title: row.name,
    type: typeLabels[row.type],
    logs: canApi('GET', '/api/v1/audit-logs') ? () => inspectorAudit(row.id) : undefined,
    fields: { 名称: row.name, 类型: typeLabels[row.type], 标识: row.id },
  })
}
function inspectMenuRecord(row: MenuNode) {
  inspect({
    title: row.name,
    type: typeLabels[row.type],
    fields: {
      名称: row.name,
      编码: row.code,
      路由或动作: row.routePath || row.actionKey,
      状态: row.status === 'ENABLED' ? '启用' : '停用',
    },
    logs: canApi('GET', '/api/v1/audit-logs') ? () => inspectorAudit(row.id) : undefined,
    edit: can('menu.update') ? () => edit(row) : undefined,
  })
}
function search() {
  filters.pageNum = 1
  void load()
}
function reset() {
  Object.assign(filters, { keyword: '', type: '', status: '', searchMode: 'DIRECT', pageNum: 1 })
  void load()
}
async function edit(node?: MenuNode, panel = 'details') {
  error.value = ''
  try {
    editing.value = node ? await menuDetail(node.id) : undefined
    editorTab.value = panel
    editorOpen.value = true
  } catch (e) {
    error.value = e instanceof Error ? e.message : '详情读取失败'
  }
}
function addButton(pageId: string | null = selectedPageId.value) {
  formParentId.value = pageId
  createType.value = 'BUTTON'
  void edit()
}
function addPage() {
  formParentId.value = selectedPageId.value ? null : parent.value
  createType.value = 'PAGE'
  void edit()
}
function addDirectory() {
  formParentId.value = selectedPageId.value ? null : parent.value
  createType.value = 'DIRECTORY'
  void edit()
}
async function saved() {
  editorOpen.value = false
  treeKey.value++
  await load()
  window.dispatchEvent(new Event('navigation-changed'))
  ElMessage.success('菜单已保存')
}
async function prepare(node: MenuNode, next: string) {
  error.value = ''
  try {
    target.value = await menuDetail(node.id)
    const impact = await menuImpact(node.id)
    command.parentId = target.value.parentId
    command.reason = ''
    impactText.value = `影响 ${impact.descendants} 个下级节点，角色引用 ${impact.roleReferences} 处。${impact.roleIntegrationReady ? '' : '角色授权尚未接入。'}`
    action.value = next
  } catch (e) {
    error.value = e instanceof Error ? e.message : '影响读取失败'
  }
}
async function execute() {
  if (!target.value || !commandRef.value || !(await commandRef.value.validate().catch(() => false)))
    return
  acting.value = true
  error.value = ''
  try {
    const body =
      action.value === 'move'
        ? { parentId: command.parentId, reason: command.reason.trim() }
        : action.value === 'status'
          ? {
              status: target.value.status === 'ENABLED' ? 'DISABLED' : 'ENABLED',
              reason: command.reason.trim(),
            }
          : { reason: command.reason.trim() }
    await menuAction(target.value, action.value, body)
    action.value = ''
    treeKey.value++
    await load()
    window.dispatchEvent(new Event('navigation-changed'))
    ElMessage.success('操作已完成')
  } catch (e) {
    error.value = e instanceof Error ? e.message : '操作失败，请刷新详情确认状态后重试'
  } finally {
    acting.value = false
  }
}
onMounted(load)
</script>

<template>
  <main class="page-content menu-page">
    <PageTitleBar
      title="菜单维护"
      subtitle="维护多级导航目录、页面路由、操作按钮与后端接口目录的绑定关系"
      compact-actions
    >
      <template v-if="tab === 'layout' && can('menu.create')" #actions>
        <div class="menu-heading-actions heading-actions">
          <el-button v-action="'menu.create'" type="primary" @click="addDirectory"
            >新增目录</el-button
          >
          <el-button v-action="'menu.create'" @click="addPage">新增页面菜单</el-button>
          <el-button v-action="'menu.create'" @click="addButton()">新增按钮</el-button>
        </div>
      </template>
    </PageTitleBar>
    <StateBanner :message="error" />
    <el-tabs v-model="tab" class="workbench-segments">
      <el-tab-pane label="菜单与按钮维护" name="layout" />
      <el-tab-pane label="接口目录（自动扫描）" name="apis" />
    </el-tabs>
    <CatalogWorkspace
      v-if="tab !== 'layout'"
      :mode="tab === 'apis' ? 'apis' : 'functions'"
      :parent-id="parent"
      @changed="saved"
      @locate="locate"
    />
    <div v-else class="menu-layout">
      <aside class="menu-directory">
        <div class="tree-heading">
          <span>菜单目录树</span>
          <el-button link type="primary" size="small" @click="select()">根目录</el-button>
        </div>
        <el-tree
          :key="treeKey"
          :indent="16"
          node-key="id"
          lazy
          :load="loadTree"
          :props="{ label: 'name', isLeaf: 'leaf' }"
          highlight-current
          @node-click="select"
        >
          <template #default="{ data }">
            <span class="menu-tree-node">
              <span class="menu-tree-name" :title="data.name">{{ data.name }}</span>
              <el-tag
                v-if="data.type === 'PAGE'"
                type="primary"
                size="small"
                effect="plain"
                >页面</el-tag
              >
            </span>
          </template>
        </el-tree>
      </aside>
      <section class="menu-content">
        <div class="scope-bar" style="margin-top: 0; margin-bottom: 12px">
          <span>当前目录：<strong>{{ parentName }}</strong></span>
        </div>
        <el-form inline class="menu-filter" @submit.prevent="search">
          <el-form-item label="名称或编码">
            <el-input
              v-model="filters.keyword"
              :maxlength="64"
              clearable
              class="filter-keyword"
              placeholder="输入关键词"
            />
          </el-form-item>
          <el-form-item label="范围">
            <el-select v-model="filters.searchMode" style="width: 126px">
              <el-option label="直属节点" value="DIRECT" />
              <el-option label="全局搜索" value="GLOBAL" />
            </el-select>
          </el-form-item>
          <el-form-item label="类型">
            <el-select v-model="filters.type" clearable style="width: 108px">
              <el-option
                v-for="(label, value) in { DIRECTORY: typeLabels.DIRECTORY, PAGE: typeLabels.PAGE }"
                :key="value"
                :label="label"
                :value="value"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="状态">
            <el-select v-model="filters.status" clearable style="width: 108px">
              <el-option label="启用" value="ENABLED" />
              <el-option label="停用" value="DISABLED" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" native-type="submit">查询</el-button>
            <el-button @click="reset">重置</el-button>
          </el-form-item>
        </el-form>
        <el-table
          v-loading="busy"
          max-height="var(--ui-list-max-height)"
          :data="rows"
          row-key="id"
          empty-text="暂无匹配菜单，可重置筛选或新增节点"
        >
          <el-table-column prop="name" label="名称" min-width="150" fixed="left">
            <template #default="{ row }">
              <button class="name-button" type="button" @click="inspectMenuRecord(row)">
                {{ row.name }}
              </button>
              <small v-if="filters.searchMode === 'GLOBAL'" class="path">{{
                row.ancestorPath.join(' / ') || '根目录'
              }}</small>
            </template>
          </el-table-column>
          <el-table-column label="类型" width="88">
            <template #default="{ row }">
              <el-tag :type="typeTagType(row.type)" effect="plain">
                {{ typeLabels[row.type as keyof typeof typeLabels] }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="页面 / 动作" min-width="190">
            <template #default="{ row }">
              <span v-if="row.routePath || row.actionKey" class="code-pill">{{
                row.routePath || row.actionKey
              }}</span>
              <span v-else class="muted">—</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" min-width="115">
            <template #default="{ row }">
              <el-tag :type="row.effectiveEnabled ? 'success' : 'info'" effect="plain">
                {{
                  row.status === 'DISABLED' ? '停用' : row.effectiveEnabled ? '启用' : '上级停用'
                }}
              </el-tag>
              <small v-if="row.hidden" class="path">界面隐藏</small>
            </template>
          </el-table-column>
          <el-table-column prop="sortOrder" label="排序" width="76" align="right">
            <template #default="{ row }">
              <span class="tabular-num">{{ row.sortOrder }}</span>
            </template>
          </el-table-column>
          <el-table-column label="更新时间" min-width="165">
            <template #default="{ row }">
              <span class="tabular-num">{{ displayTime(row.updatedAt) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" fixed="right" width="320">
            <template #default="{ row }">
              <el-button
                v-if="can('menu.update')"
                v-action="'menu.update'"
                link
                type="primary"
                @click="edit(row)"
                >编辑</el-button
              >
              <el-button
                v-if="row.type === 'PAGE' && can('menu.create')"
                link
                type="primary"
                @click="addButton(row.id)"
                >新增按钮</el-button
              >
              <el-button
                v-if="row.type !== 'DIRECTORY'"
                link
                type="primary"
                @click="edit(row, 'interfaces')"
                >关联接口</el-button
              >
              <el-button
                v-if="can('menu.move')"
                v-action="'menu.move'"
                link
                :disabled="row.protectedNode"
                @click="prepare(row, 'move')"
                >调整层级</el-button
              >
              <el-button
                v-if="can('menu.status')"
                v-action="'menu.status'"
                link
                :disabled="row.protectedNode"
                @click="prepare(row, 'status')"
                >{{ row.status === 'ENABLED' ? '停用' : '启用' }}</el-button
              >
              <el-button
                v-if="can('menu.delete')"
                v-action="'menu.delete'"
                link
                type="danger"
                :disabled="row.protectedNode || row.type === 'PAGE'"
                @click="prepare(row, 'delete')"
                >删除</el-button
              >
            </template>
          </el-table-column>
        </el-table>
        <el-pagination
          v-model:current-page="filters.pageNum"
          v-model:page-size="filters.pageSize"
          :total="total"
          :page-sizes="[10, 20, 50, 100]"
          layout="total, sizes, prev, pager, next, jumper"
          @current-change="load"
          @size-change="search"
        />
      </section>
    </div>

    <el-drawer
      v-model="editorOpen"
      :title="
        editing
          ? '编辑菜单'
          : createType === 'BUTTON'
            ? '新增页面按钮'
            : createType === 'PAGE'
              ? '新增页面菜单'
              : '新增目录'
      "
      size="min(720px, 100vw)"
      destroy-on-close
    >
      <el-tabs
        v-if="editing && editing.type !== 'DIRECTORY'"
        v-model="editorTab"
        class="workbench-segments"
      >
        <el-tab-pane label="基本信息" name="details" />
        <el-tab-pane label="关联接口" name="interfaces" />
      </el-tabs>
      <MenuApiBindings
        v-if="editorTab === 'interfaces' && editing"
        :node-id="editing.id"
        @changed="load"
      />
      <MenuForm
        v-else
        :node="editing"
        :parent-id="formParentId"
        :initial-type="createType"
        @saved="saved"
        @cancel="editorOpen = false"
      />
    </el-drawer>

    <el-dialog
      :model-value="!!action"
      :title="
        action === 'move'
          ? '调整菜单层级'
          : action === 'status'
            ? target?.status === 'ENABLED'
              ? '停用菜单'
              : '启用菜单'
            : '删除菜单'
      "
      width="min(560px, 94vw)"
      @close="action = ''"
    >
      <p style="margin-top: 0">
        <strong>{{ target?.name }}</strong>
        <span v-if="target?.code" class="code-pill" style="margin-inline-start: 6px">{{
          target.code
        }}</span>
      </p>
      <p class="muted">{{ impactText }}</p>
      <StateBanner
        v-if="action === 'status'"
        type="warning"
        message="停用将影响整棵子树的有效展示，但保留后代原状态和授权；重新启用会恢复原本启用的后代。"
      />
      <StateBanner
        v-if="action === 'delete'"
        type="warning"
        message="必须先停用且没有下级或角色引用；删除后编码与页面/动作绑定不复用。"
      />
      <el-form
        ref="commandRef"
        :model="command"
        :rules="commandRules"
        label-position="top"
        @submit.prevent="execute"
      >
        <el-form-item v-if="action === 'move'" label="新上级">
          <MenuParentSelect
            v-model="command.parentId"
            :type="target?.type || 'DIRECTORY'"
            :exclude-id="target?.id"
          />
        </el-form-item>
        <el-form-item label="操作原因" prop="reason">
          <el-input
            v-model="command.reason"
            type="textarea"
            :maxlength="200"
            show-word-limit
            placeholder="请填写2—200字的原因"
          />
        </el-form-item>
      </el-form>
      <StateBanner :message="error" />
      <template #footer>
        <el-button :disabled="acting" @click="action = ''">取消</el-button>
        <el-button type="primary" :loading="acting" @click="execute">确认操作</el-button>
      </template>
    </el-dialog>
  </main>
</template>

<style scoped>
.menu-layout {
  display: grid;
  grid-template-columns: 248px minmax(0, 1fr);
  gap: var(--workbench-section-gap);
  align-items: stretch;
}
.menu-directory,
.menu-content {
  min-width: 0;
}
.menu-tree-node {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  flex: 1;
  font-size: 13px;
}
.menu-tree-name {
  min-width: 0;
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.path {
  display: block;
  color: var(--placeholder);
  font-size: 12px;
  line-height: 1.5;
}
@media (max-width: 1000px) {
  .menu-layout {
    grid-template-columns: minmax(0, 1fr);
  }
  .menu-directory {
    max-height: 220px;
    overflow: auto;
  }
}
</style>
