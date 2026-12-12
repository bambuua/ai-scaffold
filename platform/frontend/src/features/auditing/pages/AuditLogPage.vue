<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import PageTitleBar from '../../../shared/ui/PageTitleBar.vue'
import MetricStrip, { type MetricItem } from '../../../shared/ui/MetricStrip.vue'
import StateBanner from '../../../shared/ui/StateBanner.vue'
import { request } from '../../../shared/http/client'
import { canApi } from '../../authorization/composables/useAccess'
import { auditActor, auditModule } from '../audit-display'
import { displayTime, platformTimeWithOffset } from '../../../shared/time'

interface Row {
  id: string
  module: string
  action: string
  actor: string
  objectType: string | null
  objectId: string | null
  result: string
  category: string
  traceId: string | null
  occurredAt: string
}
interface Result {
  items: Row[]
  total: number
  from: string
  until: string
  actorAccounts: Record<string, string>
  actionLabels: Record<string, string>
  modules: string[]
}
interface Detail extends Row {
  actorAccount?: string | null
  actionLabel: string
  reasonType: 'PROVIDED' | 'RESTRICTED' | 'REQUIRED_NOT_RECORDED' | 'NOT_RECORDED'
  summary: Record<string, unknown>
  summaryRestricted: boolean
}
const categories: Record<string, string> = {
  AUTHENTICATION: '认证',
  SECURITY: '安全',
  OPERATION: '业务操作',
  OTHER: '其他',
}
const outcomes: Record<string, string> = { SUCCESS: '成功', REJECTED: '拒绝', FAILED: '失败' }
const summaryLabels: Record<string, string> = {
  count: '数量',
  bytes: '字节',
  releasedAttachments: '解绑附件数',
  version: '版本',
  rows: '行数',
  affectedCount: '影响数量',
  enabled: '启用',
  code: '结果代码',
}
const route = useRoute()
const initial = () => ({
  category: '',
  result: '',
  module: '',
  actor: '',
  objectId: '',
  traceId: '',
  from: '',
  until: '',
})
const draft = reactive(initial())
let submitted = initial()
let bounds: Pick<Result, 'from' | 'until'> | undefined
const rows = ref<Row[]>([])
const actorAccounts = ref<Record<string, string>>({})
const actionLabels = ref<Record<string, string>>({})
const modules = ref<string[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(20)
const busy = ref(false)
const error = ref('')
const detail = ref<Detail>()
const detailOpen = ref(false)
const detailBusy = ref(false)
const detailError = ref('')
const copied = ref(false)
let sequence = 0
let detailSequence = 0

function outcomeTagType(result: string): 'success' | 'warning' | 'danger' | 'info' {
  if (result === 'SUCCESS') return 'success'
  if (result === 'REJECTED') return 'warning'
  if (result === 'FAILED') return 'danger'
  return 'info'
}

const metrics = computed<MetricItem[]>(() => {
  const pageSuccess = rows.value.filter((row) => row.result === 'SUCCESS').length
  const pageRisk = rows.value.filter(
    (row) => row.result === 'REJECTED' || row.result === 'FAILED',
  ).length
  return [
    {
      label: '匹配日志总数',
      value: total.value,
      hint: '默认窗口为近 24 小时',
      tone: 'brand',
    },
    {
      label: '本页成功操作',
      value: pageSuccess,
      hint: `本页共展示 ${rows.value.length} 条记录`,
      tone: 'success',
    },
    {
      label: '本页拒绝 / 失败',
      value: pageRisk,
      hint: pageRisk > 0 ? '建议抽屉核查追踪 ID 与原因' : '当前页无拒绝或失败记录',
      tone: pageRisk > 0 ? 'warning' : 'default',
    },
    {
      label: '纳管审计模块',
      value: modules.value.length,
      hint: '支持对象 ID 与追踪 ID 精确回溯',
      tone: 'default',
    },
  ]
})

async function load() {
  const id = ++sequence
  busy.value = true
  error.value = ''
  const filters = new URLSearchParams({
    pageNum: String(pageNum.value),
    pageSize: String(pageSize.value),
  })
  for (const [key, value] of Object.entries(submitted)) {
    if (value)
      filters.set(
        key,
        key === 'from' || key === 'until' ? platformTimeWithOffset(value) : value.trim(),
      )
  }
  if (bounds) {
    filters.set('from', bounds.from)
    filters.set('until', bounds.until)
  }
  try {
    const result = await request<Result>('/api/v1/audit-logs?' + filters)
    if (id !== sequence) return
    rows.value = result.items
    actorAccounts.value = result.actorAccounts
    actionLabels.value = result.actionLabels
    modules.value = result.modules
    total.value = result.total
    bounds = { from: result.from, until: result.until }
  } catch (err) {
    if (id === sequence) error.value = (err as Error).message
  } finally {
    if (id === sequence) busy.value = false
  }
}

function search() {
  submitted = { ...draft }
  bounds = undefined
  pageNum.value = 1
  void load()
}
function reset() {
  Object.assign(draft, initial())
  search()
}
async function show(row: Row) {
  const token = ++detailSequence
  detail.value = undefined
  detailError.value = ''
  copied.value = false
  detailOpen.value = true
  detailBusy.value = true
  try {
    const data = await request<Detail>('/api/v1/audit-logs/' + encodeURIComponent(row.id))
    if (token === detailSequence) detail.value = data
  } catch (err) {
    if (token === detailSequence) detailError.value = (err as Error).message
  } finally {
    if (token === detailSequence) detailBusy.value = false
  }
}
async function copyTrace() {
  if (!detail.value?.traceId) return
  try {
    await window.navigator.clipboard.writeText(detail.value.traceId)
    copied.value = true
  } catch {
    detailError.value = '复制失败，请手动复制追踪 ID。'
  }
}
onMounted(() => {
  const category = route.query.category
  if (typeof category === 'string' && category in categories) draft.category = category
  const result = route.query.result
  const traceId = route.query.traceId
  if (typeof traceId === 'string' && traceId.length <= 64) draft.traceId = traceId
  if (typeof result === 'string' && result in outcomes) draft.result = result
  search()
})
</script>

<template>
  <section class="page-content">
    <PageTitleBar
      title="操作审计"
      subtitle="按类别、结果、模块、对象 ID 与追踪 ID 精准检索平台安全与业务操作留痕"
    />
    <MetricStrip :items="metrics" />
    <div class="workbench-panel">
      <form class="workbench-filters" @submit.prevent="search">
        <el-select
          v-model="draft.category"
          class="workbench-select"
          placeholder="全部类别"
          aria-label="事件类别"
          clearable
        >
          <el-option v-for="(label, key) in categories" :key="key" :value="key" :label="label" />
        </el-select>
        <el-select
          v-model="draft.result"
          class="workbench-select"
          placeholder="全部结果"
          aria-label="操作结果"
          clearable
        >
          <el-option v-for="(label, key) in outcomes" :key="key" :value="key" :label="label" />
        </el-select>
        <el-select
          v-model="draft.module"
          class="workbench-select"
          aria-label="模块"
          placeholder="全部模块"
          clearable
        >
          <el-option v-for="code in modules" :key="code" :label="auditModule(code)" :value="code" />
        </el-select>
        <el-input
          v-model="draft.actor"
          class="filter-keyword"
          aria-label="操作者"
          placeholder="输入登录账号，如 admin"
          maxlength="128"
          clearable
        />
        <el-input
          v-model="draft.objectId"
          class="filter-keyword"
          aria-label="目标对象"
          placeholder="按对象 ID 查关联操作"
          maxlength="128"
          clearable
        />
        <el-input
          v-model="draft.traceId"
          class="filter-keyword"
          aria-label="追踪 ID"
          placeholder="从报错提示复制追踪 ID"
          maxlength="64"
          clearable
        />
        <label class="audit-time-field"
          >起始 <input v-model="draft.from" type="datetime-local"
        /></label>
        <label class="audit-time-field"
          >截止 <input v-model="draft.until" type="datetime-local"
        /></label>
        <el-button native-type="submit" type="primary">查询</el-button>
        <el-button @click="reset">重置</el-button>
      </form>
      <p class="muted audit-hint">
        筛选项均可留空。不选时间时查询最近 24 小时，单次最多 31 天。对象 ID
        可查同一业务记录的历次操作，追踪 ID 可查同一次请求。
      </p>
      <StateBanner :message="error" show-retry @retry="load" />
      <el-table
        v-loading="busy"
        max-height="var(--ui-list-max-height)"
        :data="rows"
        row-key="id"
        empty-text="没有匹配记录，可重置条件后重试"
      >
        <el-table-column label="操作时间" min-width="175">
          <template #default="{ row }">
            <span class="tabular-num">{{ displayTime(row.occurredAt) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="类别" width="105">
          <template #default="{ row }">
            <el-tag type="info" effect="plain">{{
              categories[row.category] || row.category
            }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="模块" min-width="125">
          <template #default="{ row }">{{ auditModule(row.module) }}</template>
        </el-table-column>
        <el-table-column label="操作说明" min-width="175" show-overflow-tooltip>
          <template #default="{ row }">{{ actionLabels[row.id] }}</template>
        </el-table-column>
        <el-table-column label="操作者" min-width="150" show-overflow-tooltip>
          <template #default="{ row }">{{
            auditActor(row.actor, actorAccounts[row.actor])
          }}</template>
        </el-table-column>
        <el-table-column label="结果" width="95">
          <template #default="{ row }">
            <el-tag :type="outcomeTagType(row.result)" effect="plain">
              {{ outcomes[row.result] || row.result }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="追踪 ID" min-width="145" show-overflow-tooltip>
          <template #default="{ row }">
            <span v-if="row.traceId" class="code-pill">{{ row.traceId }}</span>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column v-if="canApi('GET', '/api/v1/audit-logs/{id}')" label="操作" width="90">
          <template #default="{ row }">
            <el-button type="primary" link @click="show(row)">查看</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination
        v-model:current-page="pageNum"
        v-model:page-size="pageSize"
        :page-sizes="[20, 50, 100]"
        :total="total"
        layout="total, sizes, prev, pager, next"
        @change="load"
      />
    </div>
    <el-drawer v-model="detailOpen" title="审计详情" size="min(640px, 100vw)">
      <StateBanner :message="detailError" />
      <p v-if="detailBusy" class="muted" role="status">正在读取审计记录…</p>
      <div v-if="detail" class="audit-detail">
        <dl class="audit-kv-grid">
          <dt>操作说明</dt>
          <dd>
            {{ detail.actionLabel }} ·
            <el-tag :type="outcomeTagType(detail.result)" effect="plain" size="small">
              {{ outcomes[detail.result] || detail.result }}
            </el-tag>
          </dd>
          <dt>动作码</dt>
          <dd>
            <span class="code-pill">{{ detail.action }}</span>
          </dd>
          <dt>操作原因</dt>
          <dd class="audit-reason">
            {{
              detail.summary.reason ||
              (detail.reasonType === 'REQUIRED_NOT_RECORDED'
                ? '该操作要求填写原因，此记录未保留原因'
                : '该操作未记录原因')
            }}
          </dd>
          <dt>模块</dt>
          <dd>{{ auditModule(detail.module) }}</dd>
          <dt>操作者</dt>
          <dd>{{ auditActor(detail.actor, detail.actorAccount) }}</dd>
          <dt>时间</dt>
          <dd class="tabular-num">{{ displayTime(detail.occurredAt) }}</dd>
          <dt>对象</dt>
          <dd>
            <span>{{ detail.objectType || '—' }}</span>
            <span v-if="detail.objectId" class="code-pill" style="margin-inline-start: 6px">{{
              detail.objectId
            }}</span>
          </dd>
          <dt>追踪 ID</dt>
          <dd class="audit-trace-row">
            <span v-if="detail.traceId" class="code-pill">{{ detail.traceId }}</span>
            <span v-else class="muted">—</span>
            <el-button v-if="detail.traceId" type="primary" link @click="copyTrace">{{
              copied ? '已复制' : '复制'
            }}</el-button>
          </dd>
        </dl>
        <div class="audit-summary-section">
          <h2>摘要</h2>
          <dl
            v-if="Object.keys(detail.summary).some((key) => key !== 'reason')"
            class="audit-kv-grid"
          >
            <template v-for="(value, key) in detail.summary" :key="key">
              <template v-if="key !== 'reason'">
                <dt>{{ summaryLabels[key] || key }}</dt>
                <dd>{{ value }}</dd>
              </template>
            </template>
          </dl>
          <p v-else class="muted">
            {{ detail.summaryRestricted ? '此记录没有可展示的结构化摘要。' : '暂无摘要。' }}
          </p>
        </div>
      </div>
    </el-drawer>
  </section>
</template>

<style scoped>
.audit-time-field {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: var(--muted);
}
.audit-time-field input {
  height: var(--workbench-control-height);
  padding: 0 10px;
  border: 1px solid var(--border);
  border-radius: var(--ui-control-radius);
  background: var(--workbench-surface);
  color: var(--text);
  font-family: var(--ui-mono-family);
  font-size: 12px;
}
.audit-hint {
  margin: 0 0 12px;
  font-size: 12px;
}
.tabular-num {
  font-variant-numeric: tabular-nums;
}
.audit-detail {
  display: grid;
  gap: 20px;
}
.audit-kv-grid {
  display: grid;
  grid-template-columns: minmax(92px, auto) minmax(0, 1fr);
  gap: 10px 14px;
  margin: 0;
  padding: 14px 16px;
  background: var(--workbench-subtle);
  border: 1px solid var(--border);
  border-radius: var(--workbench-radius);
}
.audit-kv-grid dt {
  color: var(--muted);
  font-size: 13px;
  font-weight: 500;
}
.audit-kv-grid dd {
  margin: 0;
  color: var(--text);
  font-size: 13px;
  overflow-wrap: anywhere;
}
.audit-trace-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}
.audit-summary-section h2 {
  margin: 0 0 10px;
  font-size: var(--ui-section-title-size);
  font-weight: var(--ui-title-weight);
  color: var(--text);
}
</style>
