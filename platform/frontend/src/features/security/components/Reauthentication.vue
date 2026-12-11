<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import { request } from '../../../shared/http/client'
import { reauthenticate } from '../api'
defineOptions({ name: 'AuthenticationConfirmation' })
const emit = defineEmits<{ confirmed: []; close: [] }>()
const props = defineProps<{ reuseRecent?: boolean }>()
const showPassword = ref(!props.reuseRecent)
let active = true
const password = ref(''),
  busy = ref(false),
  error = ref('')
onMounted(async () => {
  if (!props.reuseRecent) return
  try {
    const session = await request<{ recentPasswordConfirmation: boolean }>('/api/v1/session', {
      cache: 'no-store',
    })
    if (active && session.recentPasswordConfirmation) {
      emit('confirmed')
      return
    }
  } catch {
    // 无法核对会话时继续走显式身份确认。
  }
  if (active) showPassword.value = true
})
onUnmounted(() => {
  active = false
})
async function submit() {
  if (busy.value || !password.value) return
  busy.value = true
  error.value = ''
  try {
    await reauthenticate(password.value)
    emit('confirmed')
  } catch (e) {
    error.value = e instanceof Error ? e.message : '身份确认失败'
  } finally {
    password.value = ''
    busy.value = false
  }
}
</script>
<template>
  <el-dialog
    v-if="showPassword"
    :model-value="true"
    append-to-body
    title="确认管理员身份"
    width="min(440px, 95vw)"
    @close="emit('close')"
  >
    <p>敏感操作需要确认当前管理员密码，验证有效期为5分钟。</p>
    <el-form label-position="top" @submit.prevent="submit"
      ><el-form-item label="当前密码"
        ><el-input
          v-model="password"
          type="password"
          autocomplete="current-password"
          show-password
          @keyup.enter="submit" /></el-form-item
    ></el-form>
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <template #footer
      ><el-button @click="emit('close')">取消</el-button
      ><el-button type="primary" :disabled="!password" :loading="busy" @click="submit"
        >验证身份</el-button
      ></template
    >
  </el-dialog>
</template>
