<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { impact, move, state, remove } from '../api/organization'
import type { Organization, Impact } from '../types/organization'
import OrganizationSelector from './OrganizationSelector.vue'
const props = defineProps<{
  item: Organization
  action: 'move' | 'enable' | 'disable' | 'delete'
}>()
const emit = defineEmits<{ close: []; saved: [] }>()
const parent = ref<string | null>(props.item.parentId),
  preview = ref<Impact | null>(null),
  busy = ref(false),
  checking = ref(false),
  error = ref(''),
  reason = ref('')
const titles = { move: '调整层级', enable: '启用', disable: '停用', delete: '删除' }
const labels: Record<string, string> = {
  CHILD_INSTITUTION: '下级机构',
  DIRECT_CHILD_INSTITUTION: '直属下级机构',
  DIRECT_CHILD_DEPARTMENT: '直属下级部门',
  DEPARTMENT: '所属部门',
  CHILD_DEPARTMENT: '下级部门',
  RESOURCE_REFERENCE: '资源引用',
}
const allowed = computed(() => props.action === 'enable' || preview.value?.canProceed)
let sequence = 0
/** 影响预览随目标变化刷新；确认提交仍由服务端在锁内重验。 */
async function check() {
  const seq = ++sequence
  preview.value = null
  error.value = ''
  if (props.action === 'enable') return
  checking.value = true
  try {
    const value = await impact(props.item, props.action, parent.value)
    if (seq === sequence) preview.value = value
  } catch (e) {
    if (seq === sequence) error.value = e instanceof Error ? e.message : '影响检查失败'
  } finally {
    if (seq === sequence) checking.value = false
  }
}
async function confirm() {
  if (!allowed.value || busy.value) return
  busy.value = true
  error.value = ''
  try {
    if (props.action === 'move') await move(props.item, parent.value)
    else if (props.action === 'delete') await remove(props.item)
    else await state(props.item, props.action, reason.value)
    emit('saved')
  } catch (e) {
    error.value = e instanceof Error ? e.message : '操作失败'
    preview.value = null
  } finally {
    busy.value = false
  }
}
onMounted(check)
watch(parent, check)
</script>
<template>
  <el-dialog
    :model-value="true"
    :title="`${titles[action]} · ${item.name}`"
    width="560px"
    :close-on-click-modal="false"
    @close="emit('close')"
    ><el-alert
      v-if="action === 'delete'"
      title="删除仅允许从未被引用的组织，删除后编码仍不可复用。"
      type="warning"
      :closable="false"
      show-icon
    /><el-form v-if="action === 'move'" label-position="top"
      ><el-form-item label="目标上级"
        ><OrganizationSelector
          v-model="parent"
          :kind="item.kind"
          :institution-id="item.kind === 'DEPARTMENT' ? item.institutionId : undefined"
          :exclude-id="item.id" /></el-form-item
    ></el-form>
    <p v-if="action === 'enable'">启用当前组织前会检查所属机构与全部上级状态，不会自动启用下级。</p>
    <el-form v-if="action === 'enable' || action === 'disable'" label-position="top">
      <el-form-item label="操作原因（选填）"
        ><el-input
          v-model="reason"
          type="textarea"
          :maxlength="500"
          show-word-limit
          :rows="3"
          placeholder="填写原因，便于后续审计追溯"
      /></el-form-item>
    </el-form>
    <div v-loading="checking" class="impact-panel">
      <template v-if="preview"
        ><el-alert
          :type="preview.canProceed ? 'success' : 'warning'"
          :title="preview.canProceed ? '检查通过，可确认执行' : '存在阻断项，请先处理'"
          :closable="false"
        />
        <ul v-if="preview.visibleDependencies.length">
          <li v-for="d in preview.visibleDependencies" :key="d.type">
            {{ labels[d.type] || d.type }}：{{ d.count }}
          </li>
        </ul>
        <p v-if="preview.unknown.length">引用来源状态未知：{{ preview.unknown.join('、') }}</p>
        <p v-if="preview.restrictedDependency">存在受限依赖。</p></template
      >
    </div>
    <el-alert v-if="error" :title="error" type="error" :closable="false" /><template #footer
      ><el-button :disabled="busy" @click="emit('close')">取消</el-button
      ><el-button v-if="action !== 'enable'" :loading="checking" @click="check">重新检查</el-button
      ><el-button
        :type="action === 'delete' ? 'danger' : 'primary'"
        :disabled="!allowed || checking"
        :loading="busy"
        @click="confirm"
        >确认{{ titles[action] }}</el-button
      ></template
    ></el-dialog
  >
</template>
