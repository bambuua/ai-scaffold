<script setup lang="ts">
import { nextTick, reactive, ref } from 'vue'
import type { FormInstance, FormRules } from 'element-plus'
import { ApiFailure, write } from '../../../shared/http/client'
const emit = defineEmits<{ close: [] }>()
const formRef = ref<FormInstance>()
const form = reactive({ username: '', displayName: '', email: '', description: '' })
const busy = ref(false),
  submitted = ref(false),
  error = ref('')
const serverErrors = ref<Record<string, string | undefined>>({})
const rules: FormRules<typeof form> = {
  username: [
    { required: true, whitespace: true, message: '请输入账号', trigger: 'blur' },
    {
      transform: (value: string) => value.trim().toLowerCase(),
      pattern: /^[a-z][a-z0-9._-]{3,63}$/,
      message: '账号须为4–64位，以英文字母开头，仅可包含字母、数字、点、下划线或连字符',
      trigger: 'blur',
    },
  ],
  displayName: [{ required: true, whitespace: true, message: '请输入姓名', trigger: 'blur' }],
  email: [
    { required: true, whitespace: true, message: '请输入联系邮箱', trigger: 'blur' },
    {
      transform: (value: string) => value.trim(),
      type: 'email',
      message: '请输入有效的联系邮箱，例如 name@company.com',
      trigger: 'blur',
    },
  ],
  description: [{ required: true, whitespace: true, message: '请填写申请说明', trigger: 'blur' }],
}

/** 本地校验失败时不发请求；服务端字段错误保留在原字段下，输入修改后才清除。 */
async function submit() {
  if (busy.value || !formRef.value) return
  busy.value = true
  error.value = ''
  serverErrors.value = {}
  await nextTick()
  try {
    if (!(await formRef.value.validate().catch(() => false))) {
      error.value = '请检查并修正标红字段后重新提交。'
      return
    }
    await write('/api/v1/registration-applications', {
      username: form.username.trim().toLowerCase(),
      displayName: form.displayName.trim(),
      email: form.email.trim(),
      description: form.description.trim(),
    })
    submitted.value = true
  } catch (e) {
    error.value = e instanceof Error ? e.message : '申请提交失败，请稍后重试。'
    if (e instanceof ApiFailure && e.details?.fields && typeof e.details.fields === 'object') {
      for (const [field, message] of Object.entries(e.details.fields)) {
        if (field in form && typeof message === 'string') serverErrors.value[field] = message
      }
    }
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <el-result
    v-if="submitted"
    icon="success"
    title="申请已接收"
    sub-title="后续由管理员联系；请勿重复提交。"
  />
  <el-form
    v-else
    ref="formRef"
    class="registration-form"
    :model="form"
    :rules="rules"
    label-position="top"
    scroll-to-error
    novalidate
    @submit.prevent="submit"
  >
    <p class="registration-notice">
      标有
      <span aria-hidden="true">*</span> 的项目均为必填。请填写真实资料，管理员审核后分配所属组织。
    </p>
    <el-form-item
      label="账号"
      prop="username"
      :error="serverErrors.username"
      for="registration-username"
    >
      <el-input
        id="registration-username"
        v-model="form.username"
        :maxlength="64"
        show-word-limit
        placeholder="例如：zhangsan.01"
        autocomplete="username"
        aria-describedby="registration-username-hint"
        @input="serverErrors.username = undefined"
      />
      <p id="registration-username-hint" class="field-hint">
        4–64位，以英文字母开头，仅支持字母、数字、点（.）、下划线（_）和连字符（-）。大写自动转小写，账号创建后不可修改。
      </p>
    </el-form-item>
    <el-form-item
      label="姓名"
      prop="displayName"
      :error="serverErrors.displayName"
      for="registration-name"
    >
      <el-input
        id="registration-name"
        v-model="form.displayName"
        :maxlength="100"
        show-word-limit
        placeholder="请输入真实姓名"
        autocomplete="name"
        aria-describedby="registration-name-hint"
        @input="serverErrors.displayName = undefined"
      />
      <p id="registration-name-hint" class="field-hint">
        用于管理员核验申请人身份，最多100个字符。
      </p>
    </el-form-item>
    <el-form-item
      label="联系邮箱"
      prop="email"
      :error="serverErrors.email"
      for="registration-email"
    >
      <el-input
        id="registration-email"
        v-model="form.email"
        type="email"
        :maxlength="254"
        placeholder="例如：name@company.com"
        autocomplete="email"
        aria-describedby="registration-email-hint"
        @input="serverErrors.email = undefined"
      />
      <p id="registration-email-hint" class="field-hint">
        请填写可联系到你的邮箱，最多254个字符；提交申请不会自动发送邮件或验证邮箱。
      </p>
    </el-form-item>
    <el-form-item
      label="申请说明"
      prop="description"
      :error="serverErrors.description"
      for="registration-description"
    >
      <el-input
        id="registration-description"
        v-model="form.description"
        type="textarea"
        :rows="3"
        :maxlength="500"
        show-word-limit
        placeholder="请说明所在单位或团队，以及申请使用平台的用途"
        aria-describedby="registration-description-hint"
        @input="serverErrors.description = undefined"
      />
      <p id="registration-description-hint" class="field-hint">
        请提供便于管理员审核的信息，最多500个字符；不要填写密码或其他敏感信息。
      </p>
    </el-form-item>
    <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
    <el-button class="registration-submit" native-type="submit" type="primary" :loading="busy"
      >提交申请</el-button
    >
  </el-form>
  <el-button text :disabled="busy" @click="emit('close')">返回登录</el-button>
</template>

<style scoped>
.registration-notice,
.field-hint {
  color: var(--el-text-color-regular);
  font-size: 13px;
  line-height: 1.6;
}
.registration-notice span {
  color: var(--el-color-danger);
}
.field-hint {
  width: 100%;
  margin: 6px 0 0;
}
.registration-form :deep(.el-form-item__error) {
  position: static;
  width: 100%;
  padding-top: 6px;
  line-height: 1.6;
}
.registration-form .el-alert {
  margin-bottom: 16px;
}
.registration-submit {
  width: 100%;
  min-height: 44px;
}
</style>
