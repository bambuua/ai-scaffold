<script setup lang="ts">
import { reactive, ref } from 'vue'
import type { FormInstance, FormRules } from 'element-plus'
import type { Role } from '../role-types'
import { createRole, editRole } from '../role-api'
const props = defineProps<{ role?: Role }>(),
  emit = defineEmits<{ saved: []; cancel: [] }>()
const form = reactive({
  code: props.role?.code || '',
  name: props.role?.name || '',
  description: props.role?.description || '',
  sortOrder: props.role?.sortOrder || 0,
})
const formRef = ref<FormInstance>(),
  busy = ref(false),
  error = ref('')
const rules: FormRules<typeof form> = {
  code: [
    {
      required: true,
      pattern: /^[a-z][a-z0-9._-]{2,63}$/,
      message: '请输入3—64位小写英文开头编码，仅含字母、数字、点、下划线和连字符',
      trigger: 'blur',
    },
  ],
  name: [{ required: true, whitespace: true, message: '请输入角色名称', trigger: 'blur' }],
}
async function save() {
  if (!formRef.value || !(await formRef.value.validate().catch(() => false))) return

  busy.value = true
  error.value = ''
  try {
    if (props.role)
      await editRole(props.role, {
        name: form.name.trim(),
        description: form.description,
        sortOrder: form.sortOrder,
      })
    else await createRole({ ...form, name: form.name.trim() })
    emit('saved')
  } catch (e) {
    error.value = e instanceof Error ? e.message : '保存失败，已保留输入供修正'
  } finally {
    busy.value = false
  }
}
</script>
<template>
  <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @submit.prevent="save"
    ><p>* 为必填项；新角色初始没有菜单、动作和成员。</p>
    <el-form-item label="角色编码" prop="code"
      ><el-input
        v-model="form.code"
        :disabled="!!role"
        :maxlength="64"
        placeholder="例如：project.viewer"
      />
      <p class="hint">3—64位小写英文开头；创建后固定，删除后不复用。</p></el-form-item
    ><el-form-item label="角色名称" prop="name"
      ><el-input
        v-model="form.name"
        :maxlength="64"
        show-word-limit
        placeholder="请输入便于业务识别的角色名称" /></el-form-item
    ><el-form-item label="排序"
      ><el-input-number v-model="form.sortOrder" :min="0" :max="99999" /></el-form-item
    ><el-form-item label="说明"
      ><el-input
        v-model="form.description"
        type="textarea"
        :maxlength="500"
        show-word-limit
        placeholder="说明职责及使用场景" /></el-form-item
    ><el-alert v-if="error" :title="error" type="error" :closable="false" />
    <div class="actions">
      <el-button :disabled="busy" @click="emit('cancel')">取消</el-button
      ><el-button type="primary" native-type="submit" :loading="busy">保存角色</el-button>
    </div></el-form
  >
</template>
<style scoped>
.hint {
  font-size: 13px;
  line-height: 1.6;
  color: var(--el-text-color-regular);
  width: 100%;
}
.actions {
  display: flex;
  justify-content: flex-end;
  margin-top: 20px;
}
:deep(.el-form-item__error) {
  position: static;
  line-height: 1.6;
}
</style>
