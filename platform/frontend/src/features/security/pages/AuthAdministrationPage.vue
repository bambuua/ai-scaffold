<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import PageTitleBar from '../../../shared/ui/PageTitleBar.vue'
import MetricStrip, { type MetricItem } from '../../../shared/ui/MetricStrip.vue'
import StateBanner from '../../../shared/ui/StateBanner.vue'
import { displayTime } from '../../../shared/time'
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

function stateTagType(value: string): 'warning' | 'success' | 'danger' | 'info' {
  if (value === 'PENDING') return 'warning'
  if (value === 'APPROVED') return 'success'
  if (value === 'REJECTED') return 'danger'
  return 'info'
}

const metrics = computed<MetricItem[]>(() => {
  if (!policy.value) return []
  return [
    {
      label: '注册方式',
      value: policy.value.registrationMode === 'CLOSED' ? '关闭注册' : '管理员审核',
      hint: '修改策略需完成二次身份认证',
      tone: 'brand',
    },
    {
      label: '会话存储',
      value: policy.value.sessionStore === 'DB' ? '数据库' : 'Redis',
      hint: '服务端会话存储引擎',
      tone: 'default',
    },
    {
      label: '企业单点登录',
      value: policy.value.ssoEnabled ? '已启用' : '未启用',
      hint: 'OIDC / SSO 接入状态',
      tone: policy.value.ssoEnabled ? 'success' : 'default',
    },
    {
      label: `当前筛选（${labels[state.value] || state.value}）`,
      value: total.value,
      hint: '匹配当前条件的注册申请',
      tone: state.value === 'PENDING' && total.value > 0 ? 'warning' : 'default',
    },
  ]
})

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
  <main class="page-content security-page">
    <PageTitleBar
      title="认证管理"
      subtitle="配置企业账号注册策略、查看单点登录部署状态并审核新账号申请"
    />
    <StateBanner :message="error" />
    <MetricStrip v-if="policy" :items="metrics" />

    <section v-if="policy" class="workbench-panel">
      <div class="panel-section-head">
        <h2>注册策略与部署状态</h2>
        <span class="muted" style="font-size: 12.5px">
          会话存储：{{ policy.sessionStore === 'DB' ? '数据库（默认）' : 'Redis' }} ·
          企业单点登录：{{ policy.ssoEnabled ? '已启用' : '未启用' }}
        </span>
      </div>
      <el-form label-position="top" class="credential-form">
        <el-form-item label="注册方式">
          <el-radio-group v-model="mode">
            <el-radio value="CLOSED">关闭注册</el-radio>
            <el-radio value="APPROVAL">管理员审核</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="变更原因">
          <el-input
            v-model="policyReason"
            type="textarea"
            :maxlength="500"
            placeholder="请填写策略变更原因"
          />
        </el-form-item>
        <el-button
          v-action="'auth.policy.update'"
          type="primary"
          :disabled="mode === policy.registrationMode || !policyReason.trim()"
          :loading="busy"
          @click="confirming = true"
          >保存策略</el-button
        >
      </el-form>
    </section>

    <section class="workbench-panel">
      <div class="panel-section-head">
        <h2>注册申请</h2>
      </div>
      <div class="workbench-filters security-toolbar">
        <el-input
          v-model="keyword"
          class="filter-keyword"
          placeholder="搜索账号 / 姓名"
          aria-label="搜索注册申请"
          clearable
          @keyup.enter="search"
        />
        <el-select v-model="state" class="workbench-select" @change="search">
          <el-option v-for="(label, value) in labels" :key="value" :label="label" :value="value" />
        </el-select>
        <el-button type="primary" @click="search">查询</el-button>
      </div>
      <el-table
        v-loading="busy"
        max-height="var(--ui-list-max-height)"
        :data="rows"
        empty-text="暂无注册申请"
      >
        <el-table-column prop="username" label="账号" min-width="140">
          <template #default="{ row }">
            <span class="code-pill">{{ row.username }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="displayName" label="姓名" min-width="100" />
        <el-table-column prop="email" label="联系邮箱（未验证）" min-width="200" />
        <el-table-column
          prop="description"
          label="申请说明"
          min-width="200"
          show-overflow-tooltip
        />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="stateTagType(row.state)" effect="plain">{{ labels[row.state] }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="申请时间" min-width="180">
          <template #default="{ row }">
            <span class="tabular-num">{{ displayTime(row.createdAt) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" fixed="right" width="180">
          <template #default="{ row }">
            <template v-if="row.state === 'PENDING'">
              <el-button
                v-action="'auth.registration.approve'"
                link
                type="primary"
                @click="select(row, true)"
                >通过</el-button
              >
              <el-button
                v-action="'auth.registration.reject'"
                link
                type="danger"
                @click="select(row, false)"
                >拒绝</el-button
              >
            </template>
            <el-button
              v-else-if="row.userId"
              link
              type="primary"
              @click="credentialUser = row.userId"
              >设置认证</el-button
            >
            <span v-else class="muted">{{ row.reviewReason }}</span>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination
        v-model:current-page="pageNum"
        v-model:page-size="pageSize"
        :total="total"
        :page-sizes="[10, 20, 50, 100]"
        layout="total, sizes, prev, pager, next"
        @current-change="load"
        @size-change="search"
      />
    </section>

    <el-dialog
      :model-value="!!selected"
      :title="approval ? '审核通过并创建账号' : '拒绝注册申请'"
      width="min(560px, 95vw)"
      @close="selected = undefined"
    >
      <p style="margin-top: 0">
        <strong>{{ selected?.displayName }}</strong> ·
        <span class="code-pill">{{ selected?.username }}</span> · {{ selected?.email }}
      </p>
      <p class="muted">{{ selected?.description }}</p>
      <el-form label-position="top">
        <template v-if="approval">
          <el-form-item label="所属机构（必选）">
            <OrganizationSelector v-model="review.institutionId" kind="INSTITUTION" />
          </el-form-item>
          <el-form-item label="所属部门（可选）">
            <OrganizationSelector
              v-model="review.departmentId"
              kind="DEPARTMENT"
              :institution-id="review.institutionId || undefined"
            />
          </el-form-item>
        </template>
        <el-form-item label="审核依据与原因">
          <el-input v-model="review.reason" type="textarea" :maxlength="500" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="selected = undefined">取消</el-button>
        <el-button
          type="primary"
          :loading="busy"
          :disabled="!review.reason.trim() || (approval && !review.institutionId)"
          @click="submitReview"
          >确认{{ approval ? '通过' : '拒绝' }}</el-button
        >
      </template>
    </el-dialog>

    <el-drawer
      :model-value="!!credentialUser"
      title="建立账户认证"
      size="min(680px, 100vw)"
      @close="credentialUser = ''"
    >
      <UserCredentialCard v-if="credentialUser" :user-id="credentialUser" />
    </el-drawer>
    <Reauthentication v-if="confirming" @confirmed="savePolicy" @close="confirming = false" />
  </main>
</template>

<style scoped>
.panel-section-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px;
  padding-bottom: 12px;
  margin-bottom: 14px;
  border-bottom: 1px solid var(--weak-border);
}
.panel-section-head h2 {
  margin: 0;
  font-size: var(--ui-section-title-size);
  font-weight: 650;
  color: var(--text);
}
</style>
