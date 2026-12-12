<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import StateBanner from '../../../shared/ui/StateBanner.vue'

const props = defineProps<{
  title: string
  name: string
  impact: string
  remove: (reason: string) => Promise<void>
}>()
const emit = defineEmits<{ close: [] }>()
const reason = ref(''),
  error = ref(''),
  busy = ref(false),
  touched = ref(false)

/** 只允许一次提交，业务冲突时保留原因并显示服务端说明。 */
async function submit() {
  touched.value = true
  if (busy.value || !reason.value.trim()) return
  busy.value = true
  error.value = ''
  try {
    await props.remove(reason.value.trim())
    ElMessage.success('已删除')
    emit('close')
  } catch (e) {
    error.value = e instanceof Error ? e.message : '删除失败，请重试'
  } finally {
    busy.value = false
  }
}
</script>
<template>
  <el-dialog
    :model-value="true"
    :title="title"
    append-to-body
    align-center
    width="min(440px, calc(100vw - 48px))"
    :style="{ maxWidth: 'calc(100vw - 48px)', boxSizing: 'border-box' }"
    :close-on-click-modal="false"
    :close-on-press-escape="!busy"
    :show-close="!busy"
    @close="emit('close')"
  >
    <div class="delete-content">
      <strong>{{ name }}</strong>
      <p>{{ impact }}</p>
      <el-form label-position="top" @submit.prevent="submit">
        <el-form-item
          required
          label="删除原因"
          :error="touched && !reason.trim() ? '请输入删除原因' : ''"
        >
          <el-input
            v-model="reason"
            aria-label="删除原因"
            type="textarea"
            :rows="3"
            maxlength="200"
            show-word-limit
            placeholder="填写删除原因"
            :disabled="busy"
            @blur="touched = true"
          />
        </el-form-item>
      </el-form>
      <StateBanner :message="error" />
    </div>
    <template #footer>
      <el-button :disabled="busy" @click="emit('close')">取消</el-button>
      <el-button type="danger" :loading="busy" :disabled="!reason.trim()" @click="submit">{{
        title
      }}</el-button>
    </template>
  </el-dialog>
</template>
<style scoped>
.delete-content {
  min-width: 0;
  max-width: 100%;
  overflow-wrap: anywhere;
  white-space: normal;
}
.delete-content strong {
  display: block;
  max-height: 18vh;
  overflow: auto;
  word-break: break-all;
}
.delete-content p {
  color: var(--muted);
  margin-block: 12px 16px;
}
</style>
