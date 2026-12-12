<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import PageTitleBar from '../../../shared/ui/PageTitleBar.vue'
import MetricStrip, { type MetricItem } from '../../../shared/ui/MetricStrip.vue'
import StateBanner from '../../../shared/ui/StateBanner.vue'
import { request } from '../../../shared/http/client'
import { canApi } from '../../authorization/composables/useAccess'
import { displayTime } from '../../../shared/time'

interface Overview {
  asOf: string
  from: string
  registrationMode: string
  sessionStore: string
  oidcEnabled: boolean
  events: { loginFailures: number; securityRejections: number }
}
const state = ref<Overview>()
const busy = ref(false)
const error = ref('')

const metrics = computed<MetricItem[]>(() => {
  if (!state.value) return []
  return [
    {
      label: '近 24 小时登录失败',
      value: state.value.events.loginFailures,
      hint: '本地账号认证失败统计',
      tone: state.value.events.loginFailures > 0 ? 'warning' : 'success',
    },
    {
      label: '近 24 小时安全拒绝',
      value: state.value.events.securityRejections,
      hint: '越权或安全策略拦截次数',
      tone: state.value.events.securityRejections > 0 ? 'danger' : 'success',
    },
    {
      label: '会话存储模式',
      value: state.value.sessionStore === 'DB' ? '数据库' : state.value.sessionStore,
      hint: state.value.registrationMode === 'CLOSED' ? '注册模式：关闭注册' : '注册模式：申请审核',
      tone: 'brand',
    },
    {
      label: '企业认证（OIDC）',
      value: state.value.oidcEnabled ? '已启用' : '未启用',
      hint: `统计截止 ${displayTime(state.value.asOf)}`,
      tone: state.value.oidcEnabled ? 'success' : 'default',
    },
  ]
})

async function load() {
  if (busy.value) return
  busy.value = true
  error.value = ''
  try {
    state.value = await request<Overview>('/api/v1/security-overview')
  } catch (err) {
    error.value = (err as Error).message
  } finally {
    busy.value = false
  }
}
onMounted(load)
</script>

<template>
  <section class="page-content">
    <PageTitleBar
      title="安全概览"
      subtitle="实时查看平台认证策略、会话存储配置与近 24 小时安全审计态势"
    >
      <template #actions>
        <el-button :loading="busy" @click="load">刷新</el-button>
      </template>
    </PageTitleBar>
    <StateBanner :message="error" show-retry @retry="load" />
    <p v-if="busy && !state" class="muted" role="status">正在读取安全状态…</p>
    <MetricStrip v-if="state" :items="metrics" />
    <div v-if="state" class="security-overview">
      <section class="workbench-panel">
        <div class="overview-card-head">
          <h2>认证策略</h2>
          <el-tag :type="state.oidcEnabled ? 'success' : 'info'" effect="plain">
            {{ state.oidcEnabled ? '企业认证已启用' : '仅本地认证' }}
          </el-tag>
        </div>
        <el-descriptions :column="1" border>
          <el-descriptions-item label="会话存储">{{
            state.sessionStore === 'DB' ? '数据库' : state.sessionStore
          }}</el-descriptions-item>
          <el-descriptions-item label="注册模式">{{
            state.registrationMode === 'CLOSED' ? '关闭注册' : '申请审核'
          }}</el-descriptions-item>
          <el-descriptions-item label="企业认证">{{
            state.oidcEnabled ? '启用' : '关闭'
          }}</el-descriptions-item>
        </el-descriptions>
        <div class="overview-links">
          <RouterLink
            v-if="canApi('GET', '/api/v1/auth/policy')"
            class="overview-link-pill"
            to="/authentication"
            >认证管理</RouterLink
          >
          <RouterLink
            v-if="canApi('GET', '/api/v1/auth/online-users')"
            class="overview-link-pill"
            to="/online"
            >在线用户</RouterLink
          >
        </div>
      </section>
      <section class="workbench-panel">
        <div class="overview-card-head">
          <h2>近 24 小时事件</h2>
          <span class="code-pill">{{ displayTime(state.asOf) }}</span>
        </div>
        <el-descriptions :column="1" border>
          <el-descriptions-item label="本地登录失败">
            <strong class="tabular-num">{{ state.events.loginFailures }}</strong>
          </el-descriptions-item>
          <el-descriptions-item label="安全拒绝">
            <strong class="tabular-num">{{ state.events.securityRejections }}</strong>
          </el-descriptions-item>
          <el-descriptions-item label="统计截止">{{
            displayTime(state.asOf)
          }}</el-descriptions-item>
        </el-descriptions>
        <div v-if="canApi('GET', '/api/v1/audit-logs')" class="overview-links">
          <RouterLink
            class="overview-link-pill"
            :to="{ path: '/audit-logs', query: { category: 'AUTHENTICATION', result: 'REJECTED' } }"
            >查看登录失败</RouterLink
          >
          <RouterLink
            class="overview-link-pill"
            :to="{ path: '/audit-logs', query: { category: 'SECURITY', result: 'REJECTED' } }"
            >查看安全拒绝</RouterLink
          >
        </div>
      </section>
    </div>
  </section>
</template>

<style scoped>
.security-overview {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 340px), 1fr));
  gap: 16px;
}
.overview-card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-block-end: 14px;
}
.overview-card-head h2 {
  margin: 0;
  font-size: var(--ui-section-title-size);
  font-weight: var(--ui-title-weight);
  color: var(--text);
}
.overview-links {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-block-start: 16px;
}
.overview-link-pill {
  display: inline-flex;
  align-items: center;
  padding: 6px 12px;
  border-radius: var(--ui-control-radius);
  border: 1px solid var(--border);
  background: var(--workbench-subtle);
  color: var(--text);
  font-size: 13px;
  font-weight: 500;
  text-decoration: none;
  transition: border-color 0.15s ease, color 0.15s ease, background-color 0.15s ease;
}
.overview-link-pill:hover {
  border-color: var(--primary);
  background: var(--primary-soft);
  color: var(--primary);
}
.tabular-num {
  font-variant-numeric: tabular-nums;
}
</style>
