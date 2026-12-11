<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import OrganizationSelector from '../../organization/components/OrganizationSelector.vue'
import { userAction } from '../api/user'
import type { UserAccount } from '../types/user'
const props = defineProps<{
  item: UserAccount
  action: 'organization' | 'disable' | 'enable' | 'close'
}>()
const emit = defineEmits<{ close: []; saved: [] }>()
const institution = ref<string | null>(props.item.institutionId),
  department = ref<string | null>(props.item.departmentId),
  reason = ref(''),
  confirmation = ref(''),
  busy = ref(false),
  error = ref('')
const title = computed(
  () =>
    ({ organization: '调整组织', disable: '停用用户', enable: '启用用户', close: '注销用户' })[
      props.action
    ],
)
watch(institution, () => {
  department.value = null
})
async function save() {
  if (busy.value) return
  if (props.action !== 'enable' && !reason.value.trim()) {
    error.value = '请填写操作原因'
    return
  }
  if (props.action === 'organization' && !institution.value) {
    error.value = '请选择所属机构'
    return
  }
  if (props.action === 'close' && confirmation.value !== props.item.username) {
    error.value = '确认账号不一致'
    return
  }
  busy.value = true
  error.value = ''
  const input: Record<string, unknown> = { version: props.item.version }
  if (props.action !== 'enable') input.reason = reason.value.trim()
  if (props.action === 'organization') {
    input.institutionId = institution.value
    input.departmentId = department.value
  }
  if (props.action === 'close') input.confirmUsername = confirmation.value
  try {
    await userAction(props.item.id, props.action, input)
    emit('saved')
  } catch (e) {
    error.value = e instanceof Error ? e.message : '操作失败'
  } finally {
    busy.value = false
  }
}
</script>
<template>
  <el-dialog
    :model-value="true"
    :title="`${title} · ${item.displayName}`"
    width="560px"
    :close-on-click-modal="false"
    @close="emit('close')"
  >
    <p>
      {{ item.username }} · {{ item.institutionName }} / {{ item.departmentName || '机构直属' }}
    </p>
    <el-form label-position="top" @submit.prevent="save">
      <template v-if="action === 'organization'">
        <el-form-item label="目标机构"
          ><OrganizationSelector
            v-model="institution"
            kind="INSTITUTION"
            placeholder="请选择目标机构"
        /></el-form-item>
        <el-form-item label="目标部门"
          ><OrganizationSelector
            v-model="department"
            kind="DEPARTMENT"
            :institution-id="institution || undefined"
            :disabled="!institution"
            placeholder="请选择部门，留空表示机构直属"
        /></el-form-item>
        <el-alert title="组织调整不会自动迁移已有工程和资产。" type="info" :closable="false" />
      </template>
      <el-alert
        v-if="action === 'close'"
        title="注销后不可恢复，账号及历史引用继续保留。"
        type="warning"
        :closable="false"
      />
      <el-form-item v-if="action !== 'enable'" label="操作原因"
        ><el-input v-model="reason" type="textarea" maxlength="500" :rows="3" show-word-limit
      /></el-form-item>
      <el-form-item v-if="action === 'close'" label="再次输入账号确认"
        ><el-input v-model="confirmation"
      /></el-form-item>
      <p v-if="action === 'enable'">启用前会检查机构和部门及其全部上级是否有效。</p>
      <el-alert v-if="error" :title="error" type="error" :closable="false" role="alert" />
    </el-form>
    <template #footer
      ><el-button :disabled="busy" @click="emit('close')">取消</el-button
      ><el-button :type="action === 'close' ? 'danger' : 'primary'" :loading="busy" @click="save"
        >确认{{ title }}</el-button
      ></template
    >
  </el-dialog>
</template>
