<script setup lang="ts">
import { ref } from 'vue'
import { write } from '../../../shared/http/client'
import PasswordFields from '../components/PasswordFields.vue'
const props = defineProps<{ token: string }>()
const emit = defineEmits<{ completed: [] }>()
const password = ref(''),
  confirmation = ref(''),
  busy = ref(false),
  error = ref(''),
  done = ref(false)
async function submit() {
  busy.value = true
  error.value = ''
  try {
    await write('/api/v1/auth/password-tickets/consume', {
      token: props.token,
      newPassword: password.value,
      confirmPassword: confirmation.value,
    })
    password.value = ''
    confirmation.value = ''
    done.value = true
  } catch (e) {
    error.value = e instanceof Error ? e.message : '密码设置失败'
  } finally {
    busy.value = false
  }
}
</script>
<template>
  <div class="login-shell">
    <section class="login-card">
      <h1>设置账户密码</h1>
      <el-result
        v-if="done"
        icon="success"
        title="密码已设置"
        sub-title="请使用新密码登录，原有会话已退出。"
        ><template #extra
          ><el-button type="primary" @click="emit('completed')">返回登录</el-button></template
        ></el-result
      >
      <el-form v-else label-position="top" @submit.prevent="submit"
        ><PasswordFields v-model:password="password" v-model:confirmation="confirmation" /><el-alert
          v-if="error"
          :title="error"
          type="error"
          :closable="false"
        /><el-button
          type="primary"
          :loading="busy"
          :disabled="!password || password !== confirmation"
          @click="submit"
          >保存密码</el-button
        ></el-form
      >
    </section>
  </div>
</template>
