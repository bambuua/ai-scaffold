<script setup lang="ts">
import { displayTime } from '../../../shared/time'
import { ref } from 'vue'
import { previewImport, commitImport, downloadTemplate } from '../api/organization'
import type { ImportPreview } from '../types/organization'
import type { UploadFile } from 'element-plus'
const emit = defineEmits<{ close: []; saved: [] }>()
const file = ref<File>(),
  task = ref<ImportPreview>(),
  busy = ref(false),
  error = ref('')
function changed(upload: UploadFile) {
  file.value = upload.raw
  task.value = undefined
  error.value = ''
}
async function preview() {
  if (!file.value) return
  busy.value = true
  error.value = ''
  try {
    task.value = await previewImport(file.value)
  } catch (e) {
    error.value = e instanceof Error ? e.message : '预检失败'
  } finally {
    busy.value = false
  }
}
async function commit() {
  if (!task.value) return
  busy.value = true
  error.value = ''
  try {
    task.value = await commitImport(task.value)
    emit('saved')
  } catch (e) {
    error.value = e instanceof Error ? e.message : '导入失败'
  } finally {
    busy.value = false
  }
}
</script>
<template>
  <el-dialog
    :model-value="true"
    title="导入组织结构"
    width="720px"
    :close-on-click-modal="false"
    @close="emit('close')"
    ><el-alert
      title="仅新增，不覆盖现有组织。确认前不会写入组织数据。"
      type="info"
      :closable="false"
    />
    <div class="transfer-actions">
      <el-button @click="downloadTemplate">下载XLSX模板</el-button>
    </div>
    <el-upload
      drag
      :auto-upload="false"
      :limit="1"
      accept=".xlsx"
      :on-change="changed"
      :on-remove="
        () => {
          file = undefined
          task = undefined
        }
      "
      ><div>选择或拖入组织工作簿</div>
      <small class="muted">最多10MB、10000行；不支持公式、宏或外链。</small></el-upload
    ><el-alert v-if="error" :title="error" type="error" :closable="false" />
    <div v-if="task" class="import-result">
      <el-alert
        :type="task.status === 'INVALID' ? 'warning' : 'success'"
        :title="
          task.status === 'COMMITTED'
            ? `已成功导入${task.rowCount}行`
            : `预检${task.errors.length ? '未通过' : '通过'} · ${task.rowCount}行`
        "
        :closable="false"
      />
      <p class="muted">预检有效期至：{{ displayTime(task.expiresAt) }}</p>
      <el-table v-if="task.errors.length" :data="task.errors" max-height="260"
        ><el-table-column prop="kind" label="类型" width="130" /><el-table-column
          prop="row"
          label="行"
          width="70" /><el-table-column prop="message" label="问题"
      /></el-table>
    </div>
    <template #footer
      ><el-button @click="emit('close')">关闭</el-button
      ><el-button :loading="busy" :disabled="!file || task?.status === 'COMMITTED'" @click="preview"
        >预检</el-button
      ><el-button
        type="primary"
        :loading="busy"
        :disabled="task?.status !== 'READY'"
        @click="commit"
        >确认导入</el-button
      ></template
    ></el-dialog
  >
</template>
