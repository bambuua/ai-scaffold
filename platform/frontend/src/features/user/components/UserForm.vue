<script setup lang="ts">
import { reactive, ref, watch } from 'vue'
import type { FormInstance, FormRules } from 'element-plus'
import OrganizationSelector from '../../organization/components/OrganizationSelector.vue'
import type { UserAccount, UserInput } from '../types/user'
import { createUser, updateUser } from '../api/user'
const props = defineProps<{ item?: UserAccount; institutionId?: string }>()
const emit = defineEmits<{ close: []; saved: [] }>()
const form = reactive<UserInput>({
  username: props.item?.username || '',
  displayName: props.item?.displayName || '',
  institutionId: props.item?.institutionId || props.institutionId || null,
  departmentId: props.item?.departmentId || null,
  employeeNo: props.item?.employeeNo || null,
  email: props.item?.email || null,
  phone: props.item?.phone || null,
  description: props.item?.description || null,
})
const formRef = ref<FormInstance>(),
  busy = ref(false),
  error = ref('')
const rules: FormRules = {
  username: [
    { required: true, message: '请输入账号', trigger: 'blur' },
    {
      pattern: /^[A-Za-z][A-Za-z0-9._-]{3,63}$/,
      message: '以字母开头，4–64位字母、数字、点、下划线或连字符',
      trigger: 'blur',
    },
  ],
  displayName: [
    { required: true, message: '请输入姓名', trigger: 'blur' },
    { max: 100, message: '最多100字', trigger: 'blur' },
  ],
  institutionId: [{ required: true, message: '请选择所属机构', trigger: 'change' }],
  email: [{ type: 'email', message: '邮箱格式不正确', trigger: 'blur' }],
  phone: [{ pattern: /^[+0-9 ()-]*$/, message: '请填写有效联系电话', trigger: 'blur' }],
}
/** 所属机构变化时丢弃旧部门，不能跨机构保留上级选择。 */
watch(
  () => form.institutionId,
  () => {
    if (!props.item) form.departmentId = null
  },
)
async function save() {
  if (busy.value || !(await formRef.value?.validate().catch(() => false))) return
  busy.value = true
  error.value = ''
  try {
    if (props.item) await updateUser(props.item, form)
    else await createUser(form)
    emit('saved')
  } catch (e) {
    error.value = e instanceof Error ? e.message : '保存失败'
  } finally {
    busy.value = false
  }
}
</script>
<template>
  <el-drawer
    :model-value="true"
    :title="item ? '编辑用户' : '新建用户'"
    size="min(640px, 100vw)"
    :close-on-click-modal="false"
    :close-on-press-escape="!busy"
    :show-close="!busy"
    @close="emit('close')"
  >
    <el-form
      ref="formRef"
      :model="form"
      :rules="rules"
      label-position="top"
      scroll-to-error
      @submit.prevent="save"
    >
      <div class="form-grid">
        <el-form-item label="账号" prop="username"
          ><el-input v-model.trim="form.username" :disabled="!!item" maxlength="64" /></el-form-item
        ><el-form-item label="姓名" prop="displayName"
          ><el-input v-model.trim="form.displayName" maxlength="100"
        /></el-form-item>
      </div>
      <el-form-item label="所属机构" prop="institutionId"
        ><OrganizationSelector
          v-model="form.institutionId"
          kind="INSTITUTION"
          placeholder="请选择所属机构"
          :disabled="!!item"
      /></el-form-item>
      <el-form-item label="所属部门"
        ><OrganizationSelector
          v-model="form.departmentId"
          kind="DEPARTMENT"
          :institution-id="form.institutionId || undefined"
          :disabled="!!item || !form.institutionId"
          placeholder="请选择部门，留空表示机构直属"
      /></el-form-item>
      <div class="form-grid">
        <el-form-item label="工号"
          ><el-input v-model.trim="form.employeeNo" maxlength="64" /></el-form-item
        ><el-form-item label="邮箱" prop="email"
          ><el-input v-model.trim="form.email" maxlength="254"
        /></el-form-item>
      </div>
      <el-form-item label="电话" prop="phone"
        ><el-input v-model.trim="form.phone" maxlength="32"
      /></el-form-item>
      <el-form-item label="描述"
        ><el-input
          v-model="form.description"
          type="textarea"
          :rows="3"
          maxlength="500"
          show-word-limit
      /></el-form-item>
      <el-alert
        v-if="!item"
        title="账号创建后，请在用户详情的账户认证中发放密码设置链接或绑定企业身份。"
        type="info"
        :closable="false"
      />
      <el-alert v-if="error" :title="error" type="error" :closable="false" role="alert" />
    </el-form>
    <template #footer
      ><el-button :disabled="busy" @click="emit('close')">取消</el-button
      ><el-button type="primary" :loading="busy" @click="save">保存</el-button></template
    >
  </el-drawer>
</template>
