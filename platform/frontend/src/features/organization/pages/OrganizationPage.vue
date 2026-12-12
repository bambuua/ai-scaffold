<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { Plus, Download, Upload, Search, Refresh, OfficeBuilding } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import PageTitleBar from '../../../shared/ui/PageTitleBar.vue'
import MetricStrip, { type MetricItem } from '../../../shared/ui/MetricStrip.vue'
import StateBanner from '../../../shared/ui/StateBanner.vue'
import { useInspector } from '../../../shared/ui/workbench-inspector'
import { actionVisible } from '../../authorization/composables/actionVisibility'
import { inspectorAudit } from '../../auditing/inspector'
import { canApi } from '../../authorization/composables/useAccess'
import { ApiFailure } from '../../../shared/http/client'
import { dictionaries, exportAll, exportCurrent } from '../api/organization'
import { useOrganizationList } from '../composables/useOrganizationList'
import type { Kind, Organization, DictionaryOption } from '../types/organization'
import InstitutionTree from '../components/InstitutionTree.vue'
import OrganizationForm from '../components/OrganizationForm.vue'
import OrganizationActionDialog from '../components/OrganizationActionDialog.vue'
import OrganizationDetail from '../components/OrganizationDetail.vue'
import OrganizationImportDialog from '../components/OrganizationImportDialog.vue'

const inspect = useInspector()
const kind = ref<Kind>('INSTITUTION')
const selected = ref<Organization | null>(null)
const treeVersion = ref(0)
const formOpen = ref(false)
const editing = ref<Organization>()
const detailItem = ref<Organization>()
const importOpen = ref(false)
const action = ref<{ item: Organization; operation: 'move' | 'enable' | 'disable' | 'delete' }>()
const dict = ref<DictionaryOption[]>([])
const exporting = ref(false)
const setupError = ref('')
const { rows, loading, error, pageNum, pageSize, total, filter, load } = useOrganizationList()

const metrics = computed<MetricItem[]>(() => {
  const activeOnPage = rows.value.filter((item) => item.status === 'ACTIVE').length
  return [
    {
      label: kind.value === 'INSTITUTION' ? '匹配机构总数' : '匹配部门总数',
      value: total.value,
      hint: filter.includeSubInstitutions ? '含下级机构范围' : '仅直属范围',
      tone: 'brand',
    },
    {
      label: '当前页启用',
      value: `${activeOnPage} / ${rows.value.length}`,
      hint: '实时反映当前分页数据',
      tone: 'success',
    },
    {
      label: '当前查询上下文',
      value: selected.value ? selected.value.name : '全部顶级机构',
      hint: selected.value ? `编码：${selected.value.code}` : '点击左侧树节点可收窄范围',
    },
  ]
})

async function refresh(reset = false) {
  if (kind.value === 'DEPARTMENT' && !selected.value) {
    rows.value = []
    total.value = 0
    return
  }
  await load(kind.value, selected.value?.id, reset)
}

async function changed() {
  formOpen.value = false
  editing.value = undefined
  action.value = undefined
  treeVersion.value++
  await refresh(true)
  ElMessage.success('操作已完成')
}

function select(item: Organization | null) {
  selected.value = item
  if (item) inspectOrganization(item)
  void refresh(true)
}

function inspectOrganization(item: Organization) {
  inspect({
    title: item.name,
    type: item.kind === 'INSTITUTION' ? '机构' : '部门',
    fields: {
      编码: item.code,
      名称: item.name,
      状态: item.status === 'ACTIVE' ? '启用' : '停用',
      类型: typeLabel(item.typeCode),
      层级: item.path.length,
    },
    logs: canApi('GET', '/api/v1/audit-logs') ? () => inspectorAudit(item.id) : undefined,
    details: () => {
      detailItem.value = item
    },
    edit: actionVisible(item.kind.toLowerCase() + '.update') ? () => edit(item) : undefined,
  })
}

function create() {
  editing.value = undefined
  formOpen.value = true
}

function edit(item: Organization) {
  editing.value = item
  formOpen.value = true
}

function typeLabel(value: string | null) {
  return (
    dict.value.find((d) => d.kind === kind.value && d.code === value)?.label || value || '未设置'
  )
}

async function download(scope: 'ALL' | 'CURRENT' = 'ALL') {
  exporting.value = true
  try {
    if (scope === 'ALL') await exportAll()
    else
      await exportCurrent(kind.value, {
        institutionId: kind.value === 'DEPARTMENT' ? selected.value?.id : undefined,
        parentId: kind.value === 'INSTITUTION' ? selected.value?.id : undefined,
        keyword: filter.keyword || undefined,
        status: filter.status || undefined,
        type: filter.type || undefined,
        includeSubInstitutions: filter.includeSubInstitutions,
      })
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '导出失败')
  } finally {
    exporting.value = false
  }
}

watch(kind, () => {
  filter.keyword = ''
  filter.status = ''
  filter.type = ''
  void refresh(true)
})

function changePage(value: number) {
  pageNum.value = value
  void refresh()
}

function changeSize(value: number) {
  pageSize.value = value
  void refresh(true)
}

onMounted(async () => {
  try {
    dict.value = await dictionaries()
  } catch (e) {
    // 字典只补充显示名称，缺少字典权限时列仍可使用原始类型编码。
    if (!(e instanceof ApiFailure && e.status === 403))
      setupError.value = e instanceof Error ? e.message : '组织类型字典读取失败'
  }
  await refresh()
})
</script>

<template>
  <main id="organization" class="page-content">
    <PageTitleBar
      title="组织管理"
      subtitle="按多级机构树维护机构与部门层级、状态及批量导入导出"
      compact-actions
    >
      <template
        #actions
        v-if="
          ['create', 'export', 'import'].some((verb) =>
            actionVisible(kind.toLowerCase() + '.' + verb),
          )
        "
      >
        <div class="heading-actions">
          <el-button
            type="primary"
            :icon="Plus"
            :disabled="kind === 'DEPARTMENT' && !selected"
            v-action="kind.toLowerCase() + '.create'"
            @click="create"
            >新建{{ kind === 'INSTITUTION' ? '机构' : '部门' }}</el-button
          >
          <el-button
            v-action="kind.toLowerCase() + '.export'"
            :icon="Download"
            :loading="exporting"
            @click="download('ALL')"
            >导出全部</el-button
          >
          <el-button
            :loading="exporting"
            :disabled="kind === 'DEPARTMENT' && !selected"
            v-action="kind.toLowerCase() + '.export'"
            @click="download('CURRENT')"
            >导出当前结果</el-button
          >
          <el-button
            v-action="kind.toLowerCase() + '.import'"
            :icon="Upload"
            @click="importOpen = true"
            >导入</el-button
          >
        </div>
      </template>
    </PageTitleBar>

    <MetricStrip :items="metrics" />
    <StateBanner :message="setupError" type="warning" />

    <div class="organization-layout">
      <aside class="directory-panel">
        <InstitutionTree :key="treeVersion" @select="select" />
        <div class="directory-note">
          <el-icon><OfficeBuilding /></el-icon>
          <span>部门归属唯一机构；用户与资源能力按模块接入。</span>
        </div>
      </aside>
      <section class="directory-main">
        <div class="section-top">
          <el-tabs v-model="kind" class="workbench-segments">
            <el-tab-pane label="机构管理" name="INSTITUTION" />
            <el-tab-pane label="部门管理" name="DEPARTMENT" />
          </el-tabs>
        </div>
        <div v-if="selected" class="scope-bar">
          <span>
            查询机构：<strong>{{ selected.name }}</strong>
          </span>
          <el-button link type="primary" @click="detailItem = selected">查看机构详情</el-button>
          <el-button link @click="select(null)">清除选择</el-button>
        </div>
        <template v-if="kind === 'INSTITUTION' || selected">
          <el-form inline class="filters" @submit.prevent="refresh(true)">
            <el-form-item>
              <el-input
                v-model="filter.keyword"
                aria-label="搜索名称或编码"
                class="filter-keyword"
                placeholder="搜索名称或编码"
                clearable
                :prefix-icon="Search"
              />
            </el-form-item>
            <el-form-item>
              <el-select
                v-model="filter.status"
                aria-label="筛选状态"
                placeholder="全部状态"
                clearable
                style="width: 130px"
              >
                <el-option label="启用" value="ACTIVE" />
                <el-option label="停用" value="DISABLED" />
              </el-select>
            </el-form-item>
            <el-form-item>
              <el-select
                v-model="filter.type"
                aria-label="筛选类型"
                placeholder="全部类型"
                clearable
                style="width: 150px"
              >
                <el-option
                  v-for="d in dict.filter((x) => x.kind === kind)"
                  :key="d.code"
                  :label="d.label"
                  :value="d.code"
                />
              </el-select>
            </el-form-item>
            <el-form-item>
              <el-checkbox v-model="filter.includeSubInstitutions" @change="refresh(true)"
                >包含下级机构</el-checkbox
              >
            </el-form-item>
            <el-form-item>
              <el-button type="primary" native-type="submit">查询</el-button>
              <el-button :icon="Refresh" aria-label="刷新" @click="refresh()" />
            </el-form-item>
          </el-form>

          <StateBanner :message="error" show-retry @retry="refresh()" />

          <el-table
            max-height="var(--ui-list-max-height)"
            v-loading="loading"
            :data="rows"
            row-key="id"
            empty-text="暂无匹配组织，可调整筛选或新建组织。"
          >
            <el-table-column label="名称 / 编码" min-width="200" show-overflow-tooltip>
              <template #default="{ row }">
                <button class="name-button" @click="inspectOrganization(row)">
                  {{ row.name }}
                </button>
                <div class="table-code" :title="row.code">{{ row.code }}</div>
              </template>
            </el-table-column>
            <el-table-column
              v-if="kind === 'DEPARTMENT'"
              label="所属机构"
              prop="institutionName"
              min-width="150"
            />
            <el-table-column label="类型" min-width="110">
              <template #default="{ row }">{{ typeLabel(row.typeCode) }}</template>
            </el-table-column>
            <el-table-column label="层级" width="76" align="right">
              <template #default="{ row }">{{ row.path.length }}</template>
            </el-table-column>
            <el-table-column label="下级" prop="childCount" width="76" align="right" />
            <el-table-column label="状态" width="94">
              <template #default="{ row }">
                <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'info'" effect="plain">
                  {{ row.status === 'ACTIVE' ? '启用' : '停用' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" min-width="270" fixed="right">
              <template #default="{ row }">
                <el-button
                  v-action="kind.toLowerCase() + '.update'"
                  link
                  type="primary"
                  @click="edit(row)"
                  >编辑</el-button
                >
                <el-button
                  v-action="kind.toLowerCase() + '.move'"
                  link
                  @click="action = { item: row, operation: 'move' }"
                  >调整层级</el-button
                >
                <el-button
                  v-action="kind.toLowerCase() + '.status'"
                  link
                  @click="
                    action = {
                      item: row,
                      operation: row.status === 'ACTIVE' ? 'disable' : 'enable',
                    }
                  "
                  >{{ row.status === 'ACTIVE' ? '停用' : '启用' }}</el-button
                >
                <el-button
                  v-action="kind.toLowerCase() + '.delete'"
                  link
                  type="danger"
                  @click="action = { item: row, operation: 'delete' }"
                  >删除</el-button
                >
              </template>
            </el-table-column>
          </el-table>

          <div class="list-footer">
            <el-pagination
              :current-page="pageNum"
              :page-size="pageSize"
              :total="total"
              :page-sizes="[10, 20, 50, 100]"
              :disabled="loading"
              layout="total, sizes, prev, pager, next, jumper"
              @current-change="changePage"
              @size-change="changeSize"
            />
          </div>
        </template>
        <el-empty v-else description="请从左侧选择机构，再管理该机构的部门。" />
        <div class="integration-note">成员与资源功能接入后，可查看组织的相关信息。</div>
      </section>
    </div>

    <OrganizationForm
      v-if="formOpen"
      :kind="kind"
      :item="editing"
      :institution-id="selected?.id"
      :parent-id="kind === 'INSTITUTION' ? selected?.id : undefined"
      :dictionaries="dict"
      @close="formOpen = false"
      @saved="changed"
    />
    <OrganizationActionDialog
      v-if="action"
      :item="action.item"
      :action="action.operation"
      @close="action = undefined"
      @saved="changed"
    />
    <OrganizationDetail v-if="detailItem" :item="detailItem" @close="detailItem = undefined" />
    <OrganizationImportDialog v-if="importOpen" @close="importOpen = false" @saved="changed" />
  </main>
</template>
