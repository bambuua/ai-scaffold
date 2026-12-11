<script setup lang="ts">
import PageTitleBar from '../../../shared/ui/PageTitleBar.vue'
import { onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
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
  <section>
    <PageTitleBar title="安全概览">
      <template #actions>
        <el-button :loading="busy" @click="load">刷新</el-button>
      </template>
    </PageTitleBar>
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <p v-if="busy && !state" role="status">正在读取安全状态…</p>
    <div v-if="state" class="security-overview">
      <section class="workbench-panel">
        <h2>认证策略</h2>
        <el-descriptions :column="1">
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
        <div class="heading-actions">
          <RouterLink v-if="canApi('GET', '/api/v1/auth/policy')" to="/authentication"
            >认证管理</RouterLink
          >
          <RouterLink v-if="canApi('GET', '/api/v1/auth/online-users')" to="/online"
            >在线用户</RouterLink
          >
        </div>
      </section>
      <section class="workbench-panel">
        <h2>近 24 小时事件</h2>
        <el-descriptions :column="1">
          <el-descriptions-item label="本地登录失败">{{
            state.events.loginFailures
          }}</el-descriptions-item>
          <el-descriptions-item label="安全拒绝">{{
            state.events.securityRejections
          }}</el-descriptions-item>
          <el-descriptions-item label="统计截止">{{
            displayTime(state.asOf)
          }}</el-descriptions-item>
        </el-descriptions>
        <div v-if="canApi('GET', '/api/v1/audit-logs')" class="heading-actions">
          <RouterLink
            :to="{ path: '/audit-logs', query: { category: 'AUTHENTICATION', result: 'REJECTED' } }"
            >查看登录失败</RouterLink
          >
          <RouterLink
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
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 320px), 1fr));
  gap: 16px;
}
</style>
