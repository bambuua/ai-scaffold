<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import PageTitleBar from '../../../shared/ui/PageTitleBar.vue'
import MetricStrip, { type MetricItem } from '../../../shared/ui/MetricStrip.vue'
import StateBanner from '../../../shared/ui/StateBanner.vue'
import { request, write } from '../../../shared/http/client'
import type { Page } from '../../../shared/types/page'
import Reauthentication from '../components/Reauthentication.vue'
import { displayTime } from '../../../shared/time'

interface Row {
  id: string
  authAccountId: string
  username: string
  displayName: string
  subjectKind: string
  sessionCount?: number
  loginMethod?: string
  loginIp?: string
  userAgent?: string
  authenticatedAt?: string
  lastAccessAt: string
  absoluteExpiresAt?: string
  idleExpiresAt?: string
  version: number
  current?: boolean
  verified?: boolean
}
const rows = ref<Row[]>([]),
  total = ref(0),
  pageNum = ref(1),
  pageSize = ref(20),
  grouped = ref(true),
  busy = ref(false),
  error = ref(''),
  target = ref<Row>(),
  confirming = ref(false)
const filters = reactive({
  keyword: '',
  subjectKind: '',
  loginMethod: '',
  ip: '',
  authAccountId: '',
})
const reason = ref(''),
  confirmSelf = ref(false)
let sequence = 0

const metrics = computed<MetricItem[]>(() => {
  const bootstrapCount = rows.value.filter((row) => row.subjectKind === 'BOOTSTRAP').length
  const totalSessionsOnPage = grouped.value
    ? rows.value.reduce((acc, row) => acc + (row.sessionCount || 0), 0)
    : rows.value.length
  return [
    {
      label: grouped.value ? '匹配在线用户' : '匹配在线会话',
      value: total.value,
      hint: grouped.value ? '按账号聚合展示' : '按单设备会话维度展示',
      tone: 'brand',
    },
    {
      label: '本页活跃会话数',
      value: totalSessionsOnPage,
      hint: `当前页记录 ${rows.value.length} 条`,
      tone: 'success',
    },
    {
      label: '本页引导管理员',
      value: bootstrapCount,
      hint: bootstrapCount > 0 ? '包含高权限引导会话' : '本页均为普通企业用户',
      tone: bootstrapCount > 0 ? 'warning' : 'default',
    },
    {
      label: '强退保护机制',
      value: '二次认证',
      hint: '强退操作需填写原因并验证身份',
      tone: 'default',
    },
  ]
})

function loginMethodLabel(method?: string) {
  if (method === 'LOCAL_PASSWORD') return '本地密码'
  if (method === 'OIDC') return '企业登录'
  return method || '—'
}

async function load() {
  const call = ++sequence
  busy.value = true
  error.value = ''
  try {
    const q = new URLSearchParams({
      pageNum: String(pageNum.value),
      pageSize: String(pageSize.value),
    })
    for (const [key, value] of Object.entries(filters)) if (value) q.set(key, value)
    const page = await request<Page<Row>>(
      `/api/v1/auth/${grouped.value ? 'online-users' : 'online-sessions'}?${q}`,
    )
    if (call !== sequence) return
    rows.value = page.items
    total.value = page.total
  } catch (e) {
    if (call === sequence) error.value = e instanceof Error ? e.message : '在线列表加载失败'
  } finally {
    if (call === sequence) busy.value = false
  }
}
function search() {
  pageNum.value = 1
  void load()
}
function drill(row: Row) {
  grouped.value = false
  filters.authAccountId = row.authAccountId
  search()
}
function select(row: Row) {
  target.value = row
  reason.value = ''
  confirmSelf.value = false
}
async function force() {
  confirming.value = false
  busy.value = true
  try {
    const row = target.value!
    await write(
      `/api/v1/auth/${grouped.value ? 'online-users' : 'online-sessions'}/${grouped.value ? row.authAccountId : row.id}/${grouped.value ? 'force-logout-all' : 'force-logout'}`,
      { version: row.version, reason: reason.value, confirmSelf: confirmSelf.value },
    )
    const self = row.current || confirmSelf.value
    target.value = undefined
    if (self) {
      const state = await request<{ authenticated: boolean }>('/api/v1/session')
      if (!state.authenticated) window.dispatchEvent(new Event('session-expired'))
    }
    await load()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '强退失败，请刷新列表'
  } finally {
    busy.value = false
  }
}
onMounted(load)
</script>

<template>
  <main class="page-content security-page">
    <PageTitleBar
      title="在线用户"
      subtitle="按账号或设备会话维度实时查看登录状态，支持二次认证后的安全强制退出"
    >
      <template #actions>
        <el-button :loading="busy" @click="load">刷新</el-button>
      </template>
    </PageTitleBar>
    <MetricStrip :items="metrics" />
    <div class="workbench-panel">
      <div class="online-mode-bar">
        <el-radio-group
          v-model="grouped"
          @change="
            () => {
              filters.authAccountId = ''
              search()
            }
          "
        >
          <el-radio-button :value="true">在线用户</el-radio-button>
          <el-radio-button :value="false">在线会话</el-radio-button>
        </el-radio-group>
        <el-button
          v-if="filters.authAccountId"
          size="small"
          @click="
            () => {
              filters.authAccountId = ''
              search()
            }
          "
          >取消账号筛选</el-button
        >
      </div>
      <div class="workbench-filters security-toolbar">
        <el-input
          v-model="filters.keyword"
          class="filter-keyword"
          placeholder="搜索账号 / 姓名"
          aria-label="搜索账号或姓名"
          clearable
          @keyup.enter="search"
        />
        <el-select
          v-model="filters.subjectKind"
          class="workbench-select"
          placeholder="全部身份"
          clearable
        >
          <el-option label="普通用户" value="USER" />
          <el-option label="引导管理员" value="BOOTSTRAP" />
        </el-select>
        <el-select
          v-model="filters.loginMethod"
          class="workbench-select"
          placeholder="全部登录方式"
          clearable
        >
          <el-option label="本地密码" value="LOCAL_PASSWORD" />
          <el-option label="企业登录" value="OIDC" />
        </el-select>
        <el-input
          v-model="filters.ip"
          class="filter-keyword"
          placeholder="登录IP"
          aria-label="登录IP"
          clearable
          @keyup.enter="search"
        />
        <el-button type="primary" @click="search">查询</el-button>
      </div>
      <StateBanner :message="error" show-retry @retry="load" />
      <el-table
        v-loading="busy"
        max-height="var(--ui-list-max-height)"
        :data="rows"
        empty-text="当前没有匹配的在线记录"
      >
        <el-table-column v-if="!grouped" type="expand">
          <template #default="{ row }">
            <div class="session-expand-box">
              <el-descriptions :column="1" border>
                <el-descriptions-item label="会话管理引用">
                  <span class="code-pill">{{ row.id }}</span>
                </el-descriptions-item>
                <el-descriptions-item label="登录时间">
                  <span class="tabular-num">{{ displayTime(row.authenticatedAt) }}</span>
                </el-descriptions-item>
                <el-descriptions-item label="无操作时退出">
                  <strong class="tabular-num">{{ displayTime(row.idleExpiresAt) }}</strong>
                  <div class="muted">
                    如果一直没有操作，将在此时间退出。继续操作会刷新此时间。
                  </div>
                </el-descriptions-item>
                <el-descriptions-item label="最晚重新登录">
                  <strong class="tabular-num">{{ displayTime(row.absoluteExpiresAt) }}</strong>
                  <div class="muted">
                    即使一直在操作，达到此时间也需要重新登录。
                  </div>
                </el-descriptions-item>
                <el-descriptions-item label="客户端（自报）">
                  {{ row.userAgent || '未提供' }}
                </el-descriptions-item>
              </el-descriptions>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="username" label="账号" min-width="150">
          <template #default="{ row }">
            <span class="code-pill">{{ row.username }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="displayName" label="姓名（登录时）" min-width="120" />
        <el-table-column label="身份" min-width="120">
          <template #default="{ row }">
            <el-tag
              :type="row.subjectKind === 'BOOTSTRAP' ? 'warning' : 'info'"
              effect="plain"
            >
              {{ row.subjectKind === 'BOOTSTRAP' ? '引导管理员' : '普通用户' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column v-if="grouped" prop="sessionCount" label="会话数" width="90" align="right">
          <template #default="{ row }">
            <strong class="tabular-num">{{ row.sessionCount }}</strong>
          </template>
        </el-table-column>
        <el-table-column v-if="!grouped" label="登录方式" width="140">
          <template #default="{ row }">{{ loginMethodLabel(row.loginMethod) }}</template>
        </el-table-column>
        <el-table-column v-if="!grouped" label="登录IP" min-width="135">
          <template #default="{ row }">
            <span v-if="row.loginIp" class="code-pill">{{ row.loginIp }}</span>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="最近活动" min-width="190">
          <template #default="{ row }">
            <span class="tabular-num">{{ displayTime(row.lastAccessAt) }}</span>
          </template>
        </el-table-column>
        <el-table-column v-if="!grouped" label="当前状态" width="130">
          <template #default="{ row }">
            <el-tag
              :type="row.current ? 'primary' : row.verified ? 'success' : 'warning'"
              effect="plain"
            >
              {{ row.current ? '当前会话' : row.verified ? '有效' : '已失效待清理' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" fixed="right" width="190">
          <template #default="{ row }">
            <el-button v-if="grouped" link type="primary" @click="drill(row)">查看会话</el-button>
            <el-button v-action="'auth.session.force'" link type="danger" @click="select(row)">{{
              grouped ? '全部强退' : '强退'
            }}</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination
        v-model:current-page="pageNum"
        v-model:page-size="pageSize"
        :page-sizes="[10, 20, 50, 100]"
        :total="total"
        layout="total, sizes, prev, pager, next"
        @current-change="load"
        @size-change="search"
      />
    </div>
    <el-dialog
      :model-value="!!target"
      title="确认强制退出"
      width="min(520px, 95vw)"
      @close="target = undefined"
    >
      <p>
        目标：<strong>{{ target?.username }}</strong>。{{
          grouped ? '该账号全部现有设备将退出。' : '仅撤销所选会话，其他设备不受影响。'
        }}已执行的业务事务不会被撤回。
      </p>
      <p v-if="!grouped" class="muted">
        登录方式：{{ loginMethodLabel(target?.loginMethod) }}；IP：{{ target?.loginIp || '未记录'
        }}{{ target?.current ? '；当前会话' : '' }}。
      </p>
      <el-form label-position="top">
        <el-form-item label="强退原因">
          <el-input v-model="reason" type="textarea" :maxlength="500" show-word-limit />
        </el-form-item>
        <el-checkbox v-model="confirmSelf">若包含当前会话，我已确认退出</el-checkbox>
      </el-form>
      <template #footer>
        <el-button @click="target = undefined">取消</el-button>
        <el-button type="danger" :disabled="!reason.trim()" @click="confirming = true"
          >确认身份并强退</el-button
        >
      </template>
    </el-dialog>
    <Reauthentication v-if="confirming" @confirmed="force" @close="confirming = false" />
  </main>
</template>

<style scoped>
.online-mode-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
  margin-block-end: 14px;
}
.session-expand-box {
  padding: 12px 16px;
  background: var(--workbench-subtle);
}
.tabular-num {
  font-variant-numeric: tabular-nums;
}
</style>
