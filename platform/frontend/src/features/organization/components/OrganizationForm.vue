<script setup lang="ts">
import { reactive, ref, watch } from 'vue'
import type { FormInstance, FormRules } from 'element-plus'
import { create, update } from '../api/organization'
import type { Kind, Organization, OrganizationInput, DictionaryOption } from '../types/organization'
import OrganizationSelector from './OrganizationSelector.vue'
import UserTablePicker from '../../user/components/UserTablePicker.vue'
import { user } from '../../user/api/user'
import type { UserAccount } from '../../user/types/user'
const props = defineProps<{
  kind: Kind
  item?: Organization
  institutionId?: string
  parentId?: string
  dictionaries: DictionaryOption[]
}>()
const emit = defineEmits<{ close: []; saved: [item: Organization] }>()
const formRef = ref<FormInstance>(),
  busy = ref(false),
  error = ref('')
const form = reactive<OrganizationInput>({
  code: props.item?.code || '',
  name: props.item?.name || '',
  institutionId: props.item?.institutionId || props.institutionId || null,
  parentId: props.item?.parentId || props.parentId || null,
  // 默认类型删除或停用后，要求明确选择其他有效类型。
  typeCode:
    props.item?.typeCode ??
    (props.kind === 'INSTITUTION' &&
    props.dictionaries.some(
      (option) => option.kind === 'INSTITUTION' && option.code === 'HEADQUARTERS' && option.enabled,
    )
      ? 'HEADQUARTERS'
      : null),
  shortName: props.item?.shortName || null,
  managerUserId: props.item?.managerUserId || null,
  contactName: props.item?.contactName || null,
  contactPhone: props.item?.contactPhone || null,
  description: props.item?.description || null,
  sortOrder: props.item?.sortOrder || 0,
})
const manager = ref<UserAccount[]>([])
const managerLoading = ref(false)
const managerError = ref('')

/** 回显失败时保留原标识，只有明确选择或清空才改变表单。 */
async function resolveManager() {
  const id = form.managerUserId
  if (!id) return
  managerLoading.value = true
  managerError.value = ''
  try {
    const account = await user(id)
    if (form.managerUserId === id) manager.value = [account]
  } catch {
    managerError.value = '原负责人资料暂不可见，未更换时保留原负责人。'
  } finally {
    managerLoading.value = false
  }
}
void resolveManager()

function changeManager(accounts: UserAccount[]) {
  manager.value = accounts
  form.managerUserId = accounts[0]?.id ?? null
  managerError.value = ''
}

/** 切换所属机构后清除旧部门上级，防止跨机构提交。 */
watch(
  () => form.institutionId,
  () => {
    if (!props.item) form.parentId = null
  },
)
const rules: FormRules = {
  code: [
    { required: true, message: '请输入编码', trigger: 'blur' },
    {
      pattern: /^[A-Za-z0-9_-]{1,64}$/,
      message: '使用1–64位字母、数字、下划线或连字符',
      trigger: 'blur',
    },
  ],
  name: [
    { required: true, message: '请输入名称', trigger: 'blur' },
    { max: 100, message: '最多100字符', trigger: 'blur' },
  ],
  institutionId: [{ required: true, message: '请选择所属机构', trigger: 'change' }],
  typeCode:
    props.kind === 'INSTITUTION'
      ? [{ required: true, message: '请选择机构类型', trigger: 'change' }]
      : [],
}
/** 只有前端规则通过后才提交，服务端仍负责权威校验；失败保留输入。 */
async function save() {
  if (busy.value) return
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  busy.value = true
  error.value = ''
  try {
    const value = props.item ? await update(props.item, form) : await create(props.kind, form)
    emit('saved', value)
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
    :title="`${item ? '编辑' : '新建'}${kind === 'INSTITUTION' ? '机构' : '部门'}`"
    size="min(640px, 100vw)"
    :close-on-click-modal="false"
    :close-on-press-escape="!busy"
    :show-close="!busy"
    @close="emit('close')"
    ><el-form
      ref="formRef"
      :model="form"
      :rules="rules"
      label-position="top"
      scroll-to-error
      @submit.prevent="save"
      ><el-form-item v-if="kind === 'DEPARTMENT'" label="所属机构" prop="institutionId"
        ><OrganizationSelector
          v-model="form.institutionId"
          kind="INSTITUTION"
          placeholder="请选择所属机构"
          :disabled="!!item"
      /></el-form-item>
      <div class="form-grid">
        <el-form-item label="编码" prop="code"
          ><el-input
            v-model.trim="form.code"
            :disabled="!!item"
            maxlength="64"
            placeholder="例如 TECH_DEPT" /></el-form-item
        ><el-form-item label="名称" prop="name"
          ><el-input v-model.trim="form.name" maxlength="100"
        /></el-form-item>
      </div>
      <div class="form-grid">
        <el-form-item label="类型" prop="typeCode"
          ><el-select v-model="form.typeCode" :clearable="kind === 'DEPARTMENT'"
            ><el-option
              v-for="d in dictionaries.filter(
                (x) => x.kind === kind && (x.enabled || x.code === item?.typeCode),
              )"
              :key="d.code"
              :label="d.label"
              :disabled="!d.enabled"
              :value="d.code" /></el-select></el-form-item
        ><el-form-item label="排序"
          ><el-input-number v-model="form.sortOrder" :min="0" :max="999999"
        /></el-form-item>
      </div>
      <el-form-item v-if="!item" label="上级"
        ><OrganizationSelector
          v-model="form.parentId"
          :kind="kind"
          :institution-id="kind === 'DEPARTMENT' ? form.institutionId || undefined : undefined"
          :disabled="kind === 'DEPARTMENT' && !form.institutionId" /></el-form-item
      ><el-form-item v-if="kind === 'INSTITUTION'" label="简称"
        ><el-input v-model="form.shortName" maxlength="100"
      /></el-form-item>
      <div v-if="kind === 'INSTITUTION'" class="form-grid">
        <el-form-item label="联系人"
          ><el-input v-model="form.contactName" maxlength="100" /></el-form-item
        ><el-form-item label="联系电话"
          ><el-input v-model="form.contactPhone" maxlength="32"
        /></el-form-item>
      </div>
      <el-form-item label="负责人">
        <UserTablePicker
          single
          title="选择负责人"
          :disabled="busy || managerLoading"
          :model-value="manager"
          @update:model-value="changeManager"
        />
        <span v-if="managerLoading">正在读取负责人…</span>
        <div v-if="managerError">
          {{ managerError }}
          <el-button link @click="resolveManager">重新加载</el-button>
          <el-button link @click="changeManager([])">清空负责人</el-button>
        </div> </el-form-item
      ><el-form-item label="描述"
        ><el-input
          v-model="form.description"
          type="textarea"
          :rows="3"
          maxlength="500"
          show-word-limit /></el-form-item
      ><el-alert v-if="error" :title="error" type="error" :closable="false" show-icon /></el-form
    ><template #footer
      ><el-button :disabled="busy" @click="emit('close')">取消</el-button
      ><el-button type="primary" :loading="busy" @click="save">保存</el-button></template
    ></el-drawer
  >
</template>
