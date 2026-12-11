<script setup lang="ts">
import PageTitleBar from '../../../shared/ui/PageTitleBar.vue'
import { displayTime } from '../../../shared/time'
import { onMounted, reactive, ref, watch } from 'vue'
import { request, write } from '../../../shared/http/client'
import type { Page } from '../../../shared/types/page'
import OrganizationSelector from '../../organization/components/OrganizationSelector.vue'
import UserCredentialCard from '../components/UserCredentialCard.vue'
import Reauthentication from '../components/Reauthentication.vue'
interface Policy {
  version: number
  registrationMode: string
  sessionStore: string
  ssoEnabled: boolean
}
interface Application {
  id: string
  username: string
  displayName: string
  email: string
  description: string
  state: string
  userId?: string
  reviewReason?: string
  createdAt: string
  version: number
}
const policy = ref<Policy>(),
  mode = ref('CLOSED'),
  policyReason = ref(''),
  confirming = ref(false),
  error = ref(''),
  busy = ref(false),
  rows = ref<Application[]>([]),
  state = ref('PENDING'),
  keyword = ref(''),
  pageNum = ref(1),
  pageSize = ref(20),
  total = ref(0),
  selected = ref<Application>(),
  approval = ref(true),
  credentialUser = ref('')
const review = reactive({
  institutionId: null as string | null,
  departmentId: null as string | null,
  reason: '',
})
watch(
  () => review.institutionId,
  () => {
    review.departmentId = null
  },
)
const labels: Record<string, string> = { PENDING: '待审核', APPROVED: '已通过', REJECTED: '已拒绝' }
async function loadPolicy() {
  policy.value = await request<Policy>('/api/v1/auth/policy')
  mode.value = policy.value.registrationMode
}
async function load() {
  busy.value = true
  error.value = ''
  try {
    const page = await request<Page<Application>>(
      `/api/v1/registration-applications?${new URLSearchParams({ state: state.value, keyword: keyword.value, pageNum: String(pageNum.value), pageSize: String(pageSize.value) })}`,
    )
    rows.value = page.items
    total.value = page.total
  } catch (e) {
    error.value = e instanceof Error ? e.message : '申请加载失败'
  } finally {
    busy.value = false
  }
}
async function savePolicy() {
  confirming.value = false
  busy.value = true
  error.value = ''
  try {
    await write(
      '/api/v1/auth/policy',
      { version: policy.value!.version, registrationMode: mode.value, reason: policyReason.value },
      'PATCH',
    )
    policyReason.value = ''
    await loadPolicy()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '策略保存失败'
  } finally {
    busy.value = false
  }
}
function search() {
  pageNum.value = 1
  void load()
}
function select(row: Application, approve: boolean) {
  selected.value = row
  approval.value = approve
  review.institutionId = null
  review.departmentId = null
  review.reason = ''
}
async function submitReview() {
  busy.value = true
  error.value = ''
  try {
    const result = await write<Application>(
      `/api/v1/registration-applications/${selected.value!.id}/${approval.value ? 'approve' : 'reject'}`,
      {
        version: selected.value!.version,
        reason: review.reason,
        ...(approval.value
          ? { institutionId: review.institutionId, departmentId: review.departmentId }
          : {}),
      },
    )
    selected.value = undefined
    await load()
    if (result.userId) credentialUser.value = result.userId
  } catch (e) {
    error.value = e instanceof Error ? e.message : '审核失败，请刷新后重试'
  } finally {
    busy.value = false
  }
}
onMounted(async () => {
  try {
    await loadPolicy()
    await load()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '初始化失败'
  }
})
</script>
<template>
  <main class="security-page">
    <PageTitleBar title="认证管理" />
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <el-card v-if="policy" shadow="never"
      ><template #header>注册策略与部署状态</template>
      <p>
        会话存储：{{ policy.sessionStore === 'DB' ? '数据库（默认）' : 'Redis' }} · 企业单点登录：{{
          policy.ssoEnabled ? '已启用' : '未启用'
        }}
      </p>
      <el-form label-position="top" class="credential-form"
        ><el-form-item label="注册方式"
          ><el-radio-group v-model="mode"
            ><el-radio value="CLOSED">关闭注册</el-radio
            ><el-radio value="APPROVAL">管理员审核</el-radio></el-radio-group
          ></el-form-item
        ><el-form-item label="变更原因"
          ><el-input v-model="policyReason" type="textarea" :maxlength="500" /></el-form-item
        ><el-button
          type="primary"
          :disabled="mode === policy.registrationMode || !policyReason.trim()"
          :loading="busy"
          v-action="'auth.policy.update'"
          @click="confirming = true"
          >保存策略</el-button
        ></el-form
      ></el-card
    >
    <el-card shadow="never" style="margin-top: 24px"
      ><template #header>注册申请</template>
      <div class="security-toolbar">
        <el-input
          v-model="keyword"
          class="filter-keyword"
          placeholder="搜索账号 / 姓名"
          aria-label="搜索注册申请"
          @keyup.enter="search"
        /><el-select v-model="state" style="width: 140px" @change="search"
          ><el-option
            v-for="(label, value) in labels"
            :key="value"
            :label="label"
            :value="value" /></el-select
        ><el-button @click="search">查询</el-button>
      </div>
      <el-table max-height="var(--ui-list-max-height)" v-loading="busy" :data="rows" empty-text="暂无注册申请"
        ><el-table-column prop="username" label="账号" min-width="130" /><el-table-column
          prop="displayName"
          label="姓名"
          min-width="100"
        /><el-table-column
          prop="email"
          label="联系邮箱（未验证）"
          min-width="200"
        /><el-table-column
          prop="description"
          label="申请说明"
          min-width="200"
          show-overflow-tooltip
        /><el-table-column label="状态" width="100"
          ><template #default="{ row }">{{ labels[row.state] }}</template></el-table-column
        ><el-table-column label="申请时间" min-width="190"
          ><template #default="{ row }">{{ displayTime(row.createdAt) }}</template></el-table-column
        ><el-table-column label="操作" fixed="right" width="180"
          ><template #default="{ row }"
            ><template v-if="row.state === 'PENDING'"
              ><el-button
                v-action="'auth.registration.approve'"
                link
                type="primary"
                @click="select(row, true)"
                >通过</el-button
              ><el-button
                v-action="'auth.registration.reject'"
                link
                type="danger"
                @click="select(row, false)"
                >拒绝</el-button
              ></template
            ><el-button
              v-else-if="row.userId"
              link
              type="primary"
              @click="credentialUser = row.userId"
              >设置认证</el-button
            ><span v-else>{{ row.reviewReason }}</span></template
          ></el-table-column
        ></el-table
      ><el-pagination
        v-model:current-page="pageNum"
        v-model:page-size="pageSize"
        :total="total"
        :page-sizes="[10, 20, 50, 100]"
        layout="total, sizes, prev, pager, next"
        @current-change="load"
        @size-change="search"
    /></el-card>
    <el-dialog
      :model-value="!!selected"
      :title="approval ? '审核通过并创建账号' : '拒绝注册申请'"
      width="min(560px, 95vw)"
      @close="selected = undefined"
      ><p>{{ selected?.displayName }} · {{ selected?.username }} · {{ selected?.email }}</p>
      <p>{{ selected?.description }}</p>
      <el-form label-position="top"
        ><template v-if="approval"
          ><el-form-item label="所属机构（必选）"
            ><OrganizationSelector
              v-model="review.institutionId"
              kind="INSTITUTION" /></el-form-item
          ><el-form-item label="所属部门（可选）"
            ><OrganizationSelector
              v-model="review.departmentId"
              kind="DEPARTMENT"
              :institution-id="review.institutionId || undefined" /></el-form-item></template
        ><el-form-item label="审核依据与原因"
          ><el-input
            v-model="review.reason"
            type="textarea"
            :maxlength="500" /></el-form-item></el-form
      ><template #footer
        ><el-button @click="selected = undefined">取消</el-button
        ><el-button
          type="primary"
          :loading="busy"
          :disabled="!review.reason.trim() || (approval && !review.institutionId)"
          @click="submitReview"
          >确认{{ approval ? '通过' : '拒绝' }}</el-button
        ></template
      ></el-dialog
    >
    <el-drawer
      :model-value="!!credentialUser"
      title="建立账户认证"
      size="min(680px, 100vw)"
      @close="credentialUser = ''"
      ><UserCredentialCard v-if="credentialUser" :user-id="credentialUser"
    /></el-drawer>
    <Reauthentication v-if="confirming" @confirmed="savePolicy" @close="confirming = false" />
  </main>
</template>
