<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { request } from '../../shared/http/client'
import RegistrationForm from './components/RegistrationForm.vue'
import { authOptions, type AuthOptions } from './api'
defineProps<{ logoUrl?: string; backgroundUrl?: string }>()
const emit = defineEmits<{ loggedIn: []; brandUnavailable: [key: string] }>()
const route = useRoute()
const router = useRouter()
const form = reactive({ realm: 'USER', username: '', password: '' }),
  busy = ref(false),
  error = ref('')
const options = ref<AuthOptions>(),
  registering = ref(false)
function enterpriseLogin() {
  if (options.value?.sso.enabled) window.location.assign(options.value.sso.entryUrl)
}
onMounted(async () => {
  if (route.path === '/login' && route.query.error !== undefined) {
    error.value = '企业登录未完成，请重试或联系管理员核对身份绑定与服务状态。'
    void router.replace('/login')
  }
  try {
    options.value = await authOptions()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '认证选项加载失败'
  }
})
/** 登录使用会话和CSRF，不在本地存储密码或高权限令牌。 */
async function login() {
  if (busy.value) return
  busy.value = true
  error.value = ''
  try {
    await request('/api/v1/session/login', {
      method: 'POST',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
      body: new URLSearchParams(form),
    })
    form.password = ''
    emit('loggedIn')
  } catch (e) {
    error.value = e instanceof Error ? e.message : '登录失败'
  } finally {
    busy.value = false
  }
}
</script>
<template>
  <div class="login-shell">
    <img
      v-if="backgroundUrl"
      :src="backgroundUrl"
      alt=""
      class="login-brand-background"
      @error="emit('brandUnavailable', 'brand.login-background')"
    />
    <section class="login-card">
      <div class="brand-symbol">
        <img v-if="logoUrl" :src="logoUrl" alt="" @error="emit('brandUnavailable', 'brand.logo')" />
        <template v-else>A</template>
      </div>
      <p class="eyebrow">AI ENGINEERING PLATFORM</p>
      <h1>{{ registering ? '申请企业账号' : '登录研发平台' }}</h1>
      <p class="muted">
        {{
          registering
            ? '提交申请后由管理员核验，通过后再建立登录凭据。'
            : '使用企业账号登录；首次登录请向管理员获取密码设置链接。'
        }}
      </p>
      <el-alert v-if="error" :title="error" type="error" :closable="false" />
      <RegistrationForm v-if="registering" @close="registering = false" />
      <el-form v-else label-position="top" @submit.prevent="login"
        ><el-form-item label="登录身份"
          ><el-radio-group v-model="form.realm"
            ><el-radio-button value="USER">企业用户</el-radio-button
            ><el-radio-button value="BOOTSTRAP">引导管理员</el-radio-button></el-radio-group
          ></el-form-item
        ><el-form-item label="账号"
          ><el-input v-model="form.username" autocomplete="username" required /></el-form-item
        ><el-form-item label="密码"
          ><el-input
            v-model="form.password"
            type="password"
            show-password
            autocomplete="current-password"
            required
            @keyup.enter="login" /></el-form-item
        ><el-button
          class="login-button"
          type="primary"
          :loading="busy"
          :disabled="!form.username || !form.password"
          @click="login"
          >登录</el-button
        ></el-form
      >
      <template v-if="!registering"
        ><el-button v-if="options?.sso.enabled" class="login-button" @click="enterpriseLogin">{{
          options.sso.displayName
        }}</el-button
        ><el-button v-if="options?.registrationMode === 'APPROVAL'" text @click="registering = true"
          >申请账号</el-button
        ><el-popover trigger="click" content="请联系管理员核验身份并发放一次性密码设置链接。"
          ><template #reference><el-button text>忘记密码</el-button></template></el-popover
        ></template
      >
    </section>
  </div>
</template>
