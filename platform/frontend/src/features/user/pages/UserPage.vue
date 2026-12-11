<script setup lang="ts">
import PageTitleBar from '../../../shared/ui/PageTitleBar.vue'
import { useInspector } from '../../../shared/ui/workbench-inspector'
import { canApi } from '../../authorization/composables/useAccess'
import { actionVisible } from '../../authorization/composables/actionVisibility'
import { inspectorAudit } from '../../auditing/inspector'
const inspect = useInspector()
import { displayTime } from '../../../shared/time'
import { onMounted, reactive, ref } from 'vue'
import { users, user } from '../api/user'
import { statusLabels } from '../types/user'
import type { UserAccount } from '../types/user'
import type { Organization } from '../../organization/types/organization'
import InstitutionTree from '../../organization/components/InstitutionTree.vue'
import OrganizationSelector from '../../organization/components/OrganizationSelector.vue'
import UserForm from '../components/UserForm.vue'
import UserActionDialog from '../components/UserActionDialog.vue'
import UserDetail from '../components/UserDetail.vue'
import '../../organization/styles/organization.css'
const rows = ref<UserAccount[]>([]),
  selected = ref<Organization | null>(null),
  total = ref(0),
  pageNum = ref(1),
  pageSize = ref(20),
  loading = ref(false),
  error = ref(''),
  creating = ref(false),
  editing = ref<UserAccount>(),
  detailId = ref('')
const action = ref<{ item: UserAccount; action: 'organization' | 'disable' | 'enable' | 'close' }>()
const filter = reactive({
  keyword: '',
  status: '',
  departmentId: null as string | null,
  includeSubInstitutions: true,
  directOnly: false,
})
let sequence = 0
/** 旧请求不能覆盖新筛选；失败时清空旧列表并保留重试入口。 */
async function load(reset = false) {
  if (reset) pageNum.value = 1
  const current = ++sequence
  loading.value = true
  error.value = ''
  try {
    const page = await users({
      ...filter,
      institutionId: selected.value?.id,
      pageNum: pageNum.value,
      pageSize: pageSize.value,
    })
    if (current !== sequence) return
    rows.value = page.items
    total.value = page.total
  } catch (e) {
    if (current === sequence) {
      error.value = e instanceof Error ? e.message : '查询失败'
      rows.value = []
      total.value = 0
    }
  } finally {
    if (current === sequence) loading.value = false
  }
}
function select(item: Organization | null) {
  selected.value = item
  filter.departmentId = null
  void load(true)
}
async function edit(item: UserAccount) {
  try {
    editing.value = await user(item.id)
  } catch (e) {
    error.value = e instanceof Error ? e.message : '读取失败'
  }
}
function inspectUser(item: UserAccount) {
  inspect({
    title: item.displayName,
    type: '用户',
    fields: {
      账号: item.username,
      姓名: item.displayName,
      机构: item.institutionName,
      部门: item.departmentName,
      状态: statusLabels[item.status],
    },
    logs: canApi('GET', '/api/v1/audit-logs') ? () => inspectorAudit(item.id) : undefined,
    details: canApi('GET', '/api/v1/users/{id}')
      ? () => {
          detailId.value = item.id
        }
      : undefined,
    edit: item.status !== 'CLOSED' && actionVisible('user.update') ? () => edit(item) : undefined,
  })
}
function directChanged() {
  filter.departmentId = null
  void load(true)
}
function closeForm() {
  creating.value = false
  editing.value = undefined
}
function saved() {
  creating.value = false
  editing.value = undefined
  action.value = undefined
  void load()
}
onMounted(() => load())
</script>
<template>
  <main class="page-content">
    <PageTitleBar title="用户管理">
      <template #actions>
        <el-button v-action="'user.create'" type="primary" @click="creating = true"
        >新建用户</el-button
      >
      </template>
    </PageTitleBar>
    <div class="organization-layout">
      <aside class="directory-panel"><InstitutionTree @select="select" /></aside>
      <section class="directory-main">
        <div v-if="selected" class="scope-bar">
          查询机构：{{ selected.name }}<el-button link @click="select(null)">清除选择</el-button>
        </div>
        <el-form inline class="filters" @submit.prevent="load(true)">
          <el-form-item
            ><el-input
              v-model.trim="filter.keyword"
              aria-label="搜索账号或姓名"
              class="filter-keyword"
              placeholder="搜索账号或姓名"
              clearable
              maxlength="100"
              @keyup.enter="load(true)"
          /></el-form-item>
          <el-form-item
            ><el-select
              v-model="filter.status"
              aria-label="用户状态"
              placeholder="全部状态"
              clearable
              style="width: 130px"
              ><el-option
                v-for="(label, value) in statusLabels"
                :key="value"
                :label="label"
                :value="value" /></el-select
          ></el-form-item>
          <el-form-item label="部门"
            ><OrganizationSelector
              v-model="filter.departmentId"
              style="width: 200px"
              kind="DEPARTMENT"
              :institution-id="selected?.id"
              :disabled="!selected || filter.directOnly"
              placeholder="全部部门"
          /></el-form-item>
          <el-form-item
            ><el-checkbox v-model="filter.includeSubInstitutions" @change="load(true)"
              >包含下级机构</el-checkbox
            ></el-form-item
          >
          <el-form-item
            ><el-checkbox v-model="filter.directOnly" @change="directChanged"
              >机构直属</el-checkbox
            ></el-form-item
          >
          <el-form-item
            ><el-button @click="load(true)">查询</el-button
            ><el-button @click="load()">刷新</el-button></el-form-item
          >
        </el-form>
        <el-alert v-if="error" :title="error" type="error" :closable="false" role="alert" />
        <el-table max-height="var(--ui-list-max-height)"
          v-loading="loading"
          :data="rows"
          row-key="id"
          empty-text="暂无匹配用户，可调整筛选或新建用户。"
        >
          <el-table-column label="账号 / 姓名" min-width="170"
            ><template #default="{ row }"
              ><button class="name-button" @click="inspectUser(row)">{{ row.displayName }}</button>
              <div class="table-code">{{ row.username }}</div></template
            ></el-table-column
          >
          <el-table-column label="机构" prop="institutionName" min-width="140" /><el-table-column
            label="部门"
            min-width="120"
            ><template #default="{ row }">{{
              row.departmentName || '机构直属'
            }}</template></el-table-column
          ><el-table-column label="工号" prop="employeeNo" min-width="90" />
          <el-table-column label="状态" width="95"
            ><template #default="{ row }"
              ><el-tag :type="row.status === 'ACTIVE' ? 'success' : 'info'">{{
                statusLabels[row.status as keyof typeof statusLabels]
              }}</el-tag></template
            ></el-table-column
          >
          <el-table-column label="更新时间" min-width="190"
            ><template #default="{ row }">{{
              displayTime(row.updatedAt)
            }}</template></el-table-column
          >
          <el-table-column label="操作" min-width="290" fixed="right"
            ><template #default="{ row }"
              ><template v-if="row.status !== 'CLOSED'"
                ><el-button v-action="'user.update'" link type="primary" @click="edit(row)"
                  >编辑</el-button
                ><el-button
                  v-action="'user.organization.change'"
                  link
                  @click="action = { item: row, action: 'organization' }"
                  >调整组织</el-button
                ><el-button
                  v-action="'user.status'"
                  link
                  @click="
                    action = { item: row, action: row.status === 'ACTIVE' ? 'disable' : 'enable' }
                  "
                  >{{ row.status === 'ACTIVE' ? '停用' : '启用' }}</el-button
                ><el-button
                  v-action="'user.status'"
                  link
                  type="danger"
                  @click="action = { item: row, action: 'close' }"
                  >注销</el-button
                ></template
              ><el-button v-else link @click="detailId = row.id">查看详情</el-button></template
            ></el-table-column
          >
        </el-table>
        <el-pagination
          v-model:current-page="pageNum"
          v-model:page-size="pageSize"
          :page-sizes="[10, 20, 50, 100]"
          :total="total"
          layout="total, sizes, prev, pager, next, jumper"
          @current-change="load()"
          @size-change="load(true)"
        />
      </section>
    </div>
    <UserForm
      v-if="creating || editing"
      :item="editing"
      :institution-id="selected?.id"
      @close="closeForm"
      @saved="saved"
    />
    <UserActionDialog
      v-if="action"
      :item="action.item"
      :action="action.action"
      @close="action = undefined"
      @saved="saved"
    />
    <UserDetail v-if="detailId" :id="detailId" @close="detailId = ''" />
  </main>
</template>
