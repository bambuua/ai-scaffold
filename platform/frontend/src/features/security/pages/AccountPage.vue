<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessageBox } from 'element-plus'
import PageTitleBar from '../../../shared/ui/PageTitleBar.vue'
import StateBanner from '../../../shared/ui/StateBanner.vue'
import { request, write } from '../../../shared/http/client'
import PasswordFields from '../components/PasswordFields.vue'

defineProps<{ guidance?: string }>()

interface Me {
  username: string
  displayName: string
  subjectKind: string
  institutionName?: string
  departmentName?: string
  loginMethod: string
  passwordState: string
  enterpriseLogoutAvailable: boolean
}
const me = ref<Me>(),
  error = ref(''),
  busy = ref(false),
  changing = ref(false)
const form = reactive({ currentPassword: '', newPassword: '', confirmPassword: '' })
async function load() {
  try {
    me.value = await request<Me>('/api/v1/me')
  } catch (e) {
    error.value = e instanceof Error ? e.message : '账户加载失败'
  }
}
async function change() {
  busy.value = true
  error.value = ''
  try {
    await write('/api/v1/me/password', form)
    window.dispatchEvent(new Event('session-expired'))
  } catch (e) {
    error.value = e instanceof Error ? e.message : '修改失败'
  } finally {
    form.currentPassword = ''
    form.newPassword = ''
    form.confirmPassword = ''
    busy.value = false
  }
}
async function logoutAll() {
  try {
    await ElMessageBox.confirm('退出当前账号的全部设备，需要重新登录。', '退出全部设备', {
      type: 'warning',
    })
    await write('/api/v1/session/logout-all')
    window.dispatchEvent(new Event('session-expired'))
  } catch (e) {
    if (e instanceof Error) error.value = e.message
  }
}
/** 企业退出使用顶层表单导航，保留CSRF且不以跨域fetch传递企业凭证。 */
async function enterpriseLogout() {
  try {
    await ElMessageBox.confirm(
      '将退出本平台并前往企业统一身份系统，影响范围由企业提供方决定。',
      '退出企业登录',
      { type: 'warning' },
    )
    const csrf = await request<{ parameterName: string; token: string }>('/api/v1/session/csrf')
    const formEl = document.createElement('form')
    formEl.method = 'POST'
    formEl.action = '/api/v1/session/oidc-logout'
    const input = document.createElement('input')
    input.type = 'hidden'
    input.name = csrf.parameterName
    input.value = csrf.token
    formEl.append(input)
    document.body.append(formEl)
    formEl.submit()
  } catch (e) {
    if (e instanceof Error) error.value = e.message
  }
}
onMounted(load)
</script>

<template>
  <main class="page-content security-page">
    <PageTitleBar title="个人账户" subtitle="查看当前身份归属、登录方式与设备会话安全设置">
      <template #actions>
        <el-button @click="logoutAll">退出全部设备</el-button>
      </template>
    </PageTitleBar>
    <StateBanner v-if="guidance" :message="guidance" type="info" />
    <StateBanner :message="error" />

    <section v-if="me" class="workbench-panel">
      <div class="account-hero">
        <span class="entity-avatar">{{ (me.displayName || me.username).slice(0, 1) }}</span>
        <div class="account-hero-meta">
          <div class="account-hero-title">
            <strong>{{ me.displayName }}</strong>
            <el-tag
              :type="me.subjectKind === 'BOOTSTRAP' ? 'warning' : 'primary'"
              effect="plain"
              size="small"
            >
              {{ me.subjectKind === 'BOOTSTRAP' ? '引导管理员' : '普通用户' }}
            </el-tag>
          </div>
          <span class="code-pill">{{ me.username }}</span>
        </div>
      </div>

      <el-descriptions :column="1" border>
        <el-descriptions-item label="账号">
          <span class="code-pill">{{ me.username }}</span>
        </el-descriptions-item>
        <el-descriptions-item label="姓名">{{ me.displayName }}</el-descriptions-item>
        <el-descriptions-item label="身份">{{
          me.subjectKind === 'BOOTSTRAP' ? '引导管理员' : '普通用户'
        }}</el-descriptions-item>
        <el-descriptions-item label="登录方式">{{
          me.loginMethod === 'OIDC' ? '企业单点登录' : '本地密码'
        }}</el-descriptions-item>
        <el-descriptions-item label="机构">{{
          me.institutionName || '独立引导身份'
        }}</el-descriptions-item>
        <el-descriptions-item label="部门">{{
          me.departmentName || '机构直属 / 不适用'
        }}</el-descriptions-item>
      </el-descriptions>

      <div class="account-actions">
        <el-button v-if="me.enterpriseLogoutAvailable" @click="enterpriseLogout"
          >退出企业登录</el-button
        >
        <el-button v-if="me.passwordState === 'READY'" @click="changing = !changing"
          >修改密码</el-button
        >
      </div>

      <StateBanner
        v-if="me.passwordState !== 'READY'"
        type="info"
        message="尚未建立本地密码，请联系管理员获取设置链接。"
      />

      <el-form v-if="changing" label-position="top" class="credential-form">
        <el-form-item label="当前密码">
          <el-input
            v-model="form.currentPassword"
            type="password"
            show-password
            autocomplete="current-password"
          />
        </el-form-item>
        <PasswordFields
          v-model:password="form.newPassword"
          v-model:confirmation="form.confirmPassword"
        />
        <el-button
          type="primary"
          :loading="busy"
          :disabled="
            !form.currentPassword || !form.newPassword || form.newPassword !== form.confirmPassword
          "
          @click="change"
          >修改并退出全部设备</el-button
        >
      </el-form>
    </section>
  </main>
</template>

<style scoped>
.account-hero {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 14px;
  margin-bottom: 16px;
  border-radius: var(--workbench-radius);
  border: 1px solid var(--border);
  background: var(--workbench-subtle);
}
.account-hero-meta {
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.account-hero-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 15px;
  color: var(--text);
}
.account-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 16px;
  margin-bottom: 12px;
}
</style>
