<script setup lang="ts">
const password = defineModel<string>('password', { required: true })
const confirmation = defineModel<string>('confirmation', { required: true })
</script>
<template>
  <p class="muted">密码须为15—128个字符，支持中文、空格和粘贴；不能使用常见密码或账号。</p>
  <el-form-item label="新密码"
    ><el-input v-model="password" type="password" show-password autocomplete="new-password"
  /></el-form-item>
  <el-form-item label="确认新密码"
    ><el-input v-model="confirmation" type="password" show-password autocomplete="new-password"
  /></el-form-item>
</template>
