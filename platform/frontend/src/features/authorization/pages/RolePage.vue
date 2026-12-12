<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { Plus, Search } from '@element-plus/icons-vue'
import { ElMessageBox, ElMessage } from 'element-plus'
import PageTitleBar from '../../../shared/ui/PageTitleBar.vue'
import MetricStrip, { type MetricItem } from '../../../shared/ui/MetricStrip.vue'
import StateBanner from '../../../shared/ui/StateBanner.vue'
import { useInspector } from '../../../shared/ui/workbench-inspector'
import { inspectorAudit } from '../../auditing/inspector'
import { rolePage, roleDetail, roleAction } from '../role-api'
import type { Role } from '../role-types'
import { actionVisible } from '../composables/actionVisibility'
import { can, canApi } from '../composables/useAccess'
import RoleForm from '../components/RoleForm.vue'
import ResourceGrantPanel from '../components/ResourceGrantPanel.vue'
import RoleDataScopes from '../components/RoleDataScopes.vue'
import RolePermissionEditor from '../components/RolePermissionEditor.vue'
import RoleMembers from '../components/RoleMembers.vue'

const inspect = useInspector()
const pending = ref<{ role: Role; action: string; body: unknown }>()
const filters = reactive({ keyword: '', status: '', kind: '', pageNum: 1, pageSize: 20 })
const rows = ref<Role[]>([])
const total = ref(0)
const busy = ref(false)
const error = ref('')
const editing = ref<Role>()
const editingOpen = ref(false)
const detail = ref<Role>()
const tab = ref('permissions')
let queryVersion = 0

const metrics = computed<MetricItem[]>(() => {
  const enabledCount = rows.value.filter((item) => item.status === 'ENABLED').length
  const customCount = rows.value.filter((item) => item.kind === 'CUSTOM').length
  const totalMembers = rows.value.reduce((sum, item) => sum + (item.memberCount || 0), 0)
  return [
    {
      label: '角色总数',
      value: total.value,
      hint: `当前页自定义 ${customCount} 个`,
      tone: 'brand',
    },
    {
      label: '当前页启用角色',
      value: `${enabledCount} / ${rows.value.length}`,
      hint: '停用角色保留关系但不生效',
      tone: 'success',
    },
    {
      label: '当前页成员绑定',
      value: totalMembers,
      hint: '按菜单、按钮、接口三集合独立授权',
    },
  ]
})

/** 清除筛选或提交查询后从第一页重新读取。 */
function search() {
  filters.pageNum = 1
  void load()
}

async function load() {
  const v = ++queryVersion
  busy.value = true
  try {
    const p = await rolePage(filters)
    if (v !== queryVersion) return
    rows.value = p.items
    total.value = p.total
    error.value = ''
  } catch (e) {
    error.value = e instanceof Error ? e.message : '角色读取失败'
  } finally {
    if (v === queryVersion) busy.value = false
  }
}

async function edit(row?: Role) {
  try {
    editing.value = row
    editingOpen.value = true
  } catch (e) {
    error.value = e instanceof Error ? e.message : '详情读取失败'
  }
}

async function saved() {
  editingOpen.value = false
  await load()
  ElMessage.success('角色资料已保存')
}

async function open(row: Role, next = 'permissions') {
  try {
    detail.value = canApi('GET', '/api/v1/roles/{id}') ? await roleDetail(row.id) : row
    tab.value =
      next === 'permissions' && !canApi('GET', '/api/v1/roles/{id}/resource-grants') ? 'info' : next
  } catch (e) {
    error.value = e instanceof Error ? e.message : '角色详情读取失败'
  }
}

function inspectRole(row: Role) {
  inspect({
    title: row.name,
    type: '角色',
    fields: {
      编码: row.code,
      类型: row.kind === 'BUILTIN' ? '内置' : '自定义',
      状态: row.status === 'ENABLED' ? '启用' : '停用',
      成员: row.memberCount,
    },
    logs: canApi('GET', '/api/v1/audit-logs') ? () => inspectorAudit(row.id) : undefined,
    details: () => open(row),
    edit:
      row.kind === 'CUSTOM' && canApi('PUT', '/api/v1/roles/{id}') ? () => edit(row) : undefined,
  })
}

async function change(row: Role, action: string) {
  try {
    const current = row
    const verb = action === 'delete' ? '删除' : current.status === 'ENABLED' ? '停用' : '启用'
    const result = await ElMessageBox.prompt(
      `${verb} ${row.name}（${row.code}）？当前关联 ${current.memberCount} 人。停用将保留关联但不生效，启用会恢复原成员的已保存授权；删除前须先停用并移除成员。`,
      '确认角色' + verb,
      {
        inputPlaceholder: '请填写2—200字原因',
        inputValidator: (v: string) =>
          (v.trim().length >= 2 && v.trim().length <= 200) || '原因须为2—200字',
        confirmButtonText: '确认' + verb,
        cancelButtonText: '取消',
      },
    )
    pending.value = {
      role: current,
      action,
      body:
        action === 'status'
          ? {
              status: current.status === 'ENABLED' ? 'DISABLED' : 'ENABLED',
              reason: result.value.trim(),
            }
          : { reason: result.value.trim() },
    }
    await commit()
  } catch (e) {
    if (e !== 'cancel' && e !== 'close')
      error.value = e instanceof Error ? e.message : '操作失败，请核对最新版本'
  }
}

async function commit() {
  if (!pending.value) return
  try {
    await roleAction(pending.value.role, pending.value.action, pending.value.body)
    await load()
    window.dispatchEvent(new Event('navigation-changed'))
  } catch (e) {
    error.value = e instanceof Error ? e.message : '操作失败，已保留原数据'
  } finally {
    pending.value = undefined
  }
}

onMounted(load)
</script>

<template>
  <main class="role-page">
    <PageTitleBar
      title="角色与权限"
      subtitle="配置角色基本信息、菜单/按钮/接口三类独立授权及数据访问范围"
    >
      <template #actions>
        <el-button
          v-action="'rbac.role.create'"
          v-if="canApi('POST', '/api/v1/roles')"
          type="primary"
          :icon="Plus"
          @click="edit()"
          >新增角色</el-button
        >
      </template>
    </PageTitleBar>

    <MetricStrip :items="metrics" />
    <StateBanner :message="error" show-retry @retry="load" />

    <div class="workbench-panel">
      <el-form inline class="workbench-filters" @submit.prevent="search">
        <el-form-item label="编码或名称">
          <el-input
            v-model="filters.keyword"
            :maxlength="64"
            class="filter-keyword"
            placeholder="搜索角色"
            :prefix-icon="Search"
            clearable
            @clear="search"
          />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="filters.status" clearable @clear="search" style="width: 120px">
            <el-option label="启用" value="ENABLED" />
            <el-option label="停用" value="DISABLED" />
          </el-select>
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="filters.kind" clearable @clear="search" style="width: 120px">
            <el-option label="自定义" value="CUSTOM" />
            <el-option label="内置" value="BUILTIN" />
          </el-select>
        </el-form-item>
        <el-button native-type="submit" type="primary">查询角色</el-button>
      </el-form>

      <el-table
        max-height="var(--ui-list-max-height)"
        v-loading="busy"
        :data="rows"
        row-key="id"
        empty-text="暂无角色或筛选无结果"
      >
        <el-table-column label="角色名称" min-width="160" fixed="left">
          <template #default="{ row }">
            <button class="name-button" type="button" @click="inspectRole(row)">
              {{ row.name }}
            </button>
          </template>
        </el-table-column>
        <el-table-column label="编码" min-width="190">
          <template #default="{ row }">
            <span class="code-pill" :title="row.code">{{ row.code }}</span>
          </template>
        </el-table-column>
        <el-table-column label="类型" width="96">
          <template #default="{ row }">
            <el-tag :type="row.kind === 'BUILTIN' ? 'primary' : 'info'" effect="plain">
              {{ row.kind === 'BUILTIN' ? '内置' : '自定义' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 'ENABLED' ? 'success' : 'info'" effect="plain">
              {{ row.status === 'ENABLED' ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="memberCount" label="成员数" width="90" align="right" />
        <el-table-column prop="sortOrder" label="排序" width="76" align="right" />
        <el-table-column label="操作" width="310" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="open(row)">详情与授权</el-button>
            <el-button v-if="can('rbac.member.read')" link @click="open(row, 'members')"
              >成员</el-button
            >
            <template v-if="row.kind === 'CUSTOM'">
              <el-button
                v-action="'rbac.role.update'"
                v-if="canApi('PUT', '/api/v1/roles/{id}')"
                link
                @click="edit(row)"
                >编辑</el-button
              >
              <el-button
                v-action="'rbac.role.status'"
                v-if="canApi('POST', '/api/v1/roles/{id}/status')"
                link
                @click="change(row, 'status')"
                >{{ row.status === 'ENABLED' ? '停用' : '启用' }}</el-button
              >
              <el-button
                v-action="'rbac.role.delete'"
                v-if="canApi('POST', '/api/v1/roles/{id}/delete')"
                link
                type="danger"
                @click="change(row, 'delete')"
                >删除</el-button
              >
            </template>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination
        v-model:current-page="filters.pageNum"
        v-model:page-size="filters.pageSize"
        :total="total"
        :page-sizes="[10, 20, 50, 100]"
        layout="total,sizes,prev,pager,next,jumper"
        @current-change="load"
        @size-change="
          () => {
            filters.pageNum = 1
            load()
          }
        "
      />
    </div>

    <el-dialog
      v-model="editingOpen"
      :title="editing ? '编辑角色' : '新增角色'"
      width="min(540px, calc(100vw - 32px))"
      destroy-on-close
    >
      <RoleForm :role="editing" @saved="saved" @cancel="editingOpen = false" />
    </el-dialog>

    <el-drawer
      :model-value="!!detail"
      :title="`${detail?.name || ''}（${detail?.code || ''}）`"
      size="min(980px, 100vw)"
      destroy-on-close
      @close="detail = undefined"
    >
      <template v-if="detail">
        <div class="role-drawer-meta">
          <el-tag :type="detail.kind === 'BUILTIN' ? 'primary' : 'info'" effect="plain">
            {{ detail.kind === 'BUILTIN' ? '内置角色' : '自定义角色' }}
          </el-tag>
          <el-tag :type="detail.status === 'ENABLED' ? 'success' : 'info'" effect="plain">
            {{ detail.status === 'ENABLED' ? '启用' : '停用' }}
          </el-tag>
          <span class="code-pill">{{ detail.code }}</span>
        </div>

        <el-tabs v-model="tab">
          <el-tab-pane label="基本信息" name="info">
            <el-descriptions :column="2" border>
              <el-descriptions-item label="编码">{{ detail.code }}</el-descriptions-item>
              <el-descriptions-item label="名称">{{ detail.name }}</el-descriptions-item>
              <el-descriptions-item label="状态">{{
                detail.status === 'ENABLED' ? '启用' : '停用'
              }}</el-descriptions-item>
              <el-descriptions-item label="成员数">{{ detail.memberCount }}</el-descriptions-item>
              <el-descriptions-item :span="2" label="说明">{{
                detail.description || '未填写'
              }}</el-descriptions-item>
            </el-descriptions>
          </el-tab-pane>
          <el-tab-pane
            v-if="canApi('GET', '/api/v1/roles/{id}/resource-grants')"
            label="功能授权"
            name="permissions"
            lazy
          >
            <RolePermissionEditor
              :key="detail.id"
              :role-id="detail.id"
              :editable="
                detail.kind === 'CUSTOM' &&
                canApi('PUT', '/api/v1/roles/{id}/resource-grants') &&
                actionVisible('rbac.role.permissions')
              "
            />
          </el-tab-pane>
          <el-tab-pane
            v-if="canApi('GET', '/api/v1/roles/{id}/data-scopes')"
            label="数据范围"
            name="dataScopes"
            lazy
          >
            <RoleDataScopes
              :can-read-members="canApi('POST', '/api/v1/roles/{id}/data-scopes/members')"
              :key="detail.id"
              :role-id="detail.id"
              :editable="
                detail.kind === 'CUSTOM' && canApi('PUT', '/api/v1/roles/{id}/data-scopes')
              "
            />
          </el-tab-pane>
          <el-tab-pane
            v-if="
              detail.kind === 'CUSTOM' &&
              canApi('GET', '/api/v1/resource-grants/types') &&
              canApi('GET', '/api/v1/resource-grants')
            "
            name="resourceGrants"
            label="资源授权"
            lazy
          >
            <ResourceGrantPanel :key="detail.id" :role-id="detail.id" />
          </el-tab-pane>
          <el-tab-pane v-if="can('rbac.member.read')" label="成员" name="members" lazy>
            <RoleMembers
              :key="detail.id"
              :role-id="detail.id"
              :protected-role="detail.kind === 'BUILTIN'"
            />
          </el-tab-pane>
        </el-tabs>
      </template>
    </el-drawer>
  </main>
</template>

<style scoped>
.role-drawer-meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 14px;
}
</style>
