<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import StateBanner from '../../../shared/ui/StateBanner.vue'
import { request, write } from '../../../shared/http/client'
import { brandImageUrl, loadBrandImages, type BrandImage } from '../../../shared/http/branding'
import { canApi } from '../../authorization/composables/useAccess'

const rows = ref<BrandImage[]>([])
const current = ref<BrandImage>()
const restoring = ref(false)
const error = ref('')
const loadError = ref('')
const file = ref<File>()
const preview = ref('')
const reason = ref('')
const saving = ref(false)

async function load() {
  loadError.value = ''
  try {
    rows.value = await loadBrandImages()
  } catch (err) {
    loadError.value = (err as Error).message
  }
}

function clearPreview() {
  if (preview.value) window.URL.revokeObjectURL(preview.value)
  preview.value = ''
  file.value = undefined
}

function close() {
  current.value = undefined
  clearPreview()
}

function open(row: BrandImage, reset: boolean) {
  clearPreview()
  current.value = row
  restoring.value = reset
  reason.value = ''
  error.value = ''
}

function select(event: Event) {
  if (!(event.target instanceof window.HTMLInputElement)) return
  clearPreview()
  error.value = ''
  const candidate = event.target.files?.[0]
  if (!candidate || !current.value) return
  if (
    candidate.size > current.value.maxBytes ||
    !['image/png', 'image/jpeg'].includes(candidate.type)
  ) {
    event.target.value = ''
    error.value = '请选择符合大小限制的 PNG 或 JPEG 图片。'
    return
  }
  file.value = candidate
  preview.value = window.URL.createObjectURL(candidate)
}

async function save() {
  const row = current.value
  if (!row || saving.value) return
  const path = '/api/v1/settings/branding/' + encodeURIComponent(row.key)
  const headers = { 'If-Match': '"' + row.version + '"' }
  error.value = ''
  saving.value = true
  try {
    if (restoring.value) {
      await write(path + '/reset', { reason: reason.value }, 'POST', headers)
    } else if (file.value) {
      const body = new FormData()
      body.append('file', file.value)
      body.append('reason', reason.value)
      await request(path + '/image', { method: 'PUT', headers, body })
    }
    current.value = undefined
    clearPreview()
    await load()
    window.dispatchEvent(new Event('brand-display-changed'))
  } catch (err) {
    error.value = (err as Error).message
  } finally {
    saving.value = false
  }
}
onMounted(load)
onUnmounted(clearPreview)
</script>

<template>
  <section class="workbench-panel">
    <div class="brand-section-head">
      <h2>品牌图片</h2>
    </div>
    <StateBanner :message="loadError" show-retry @retry="load" />
    <el-table :data="rows" row-key="key">
      <el-table-column prop="label" label="配置项" min-width="150" />
      <el-table-column label="当前位置" min-width="160">
        <template #default="{ row }">{{
          row.key === 'brand.logo' ? '登录页和平台导航栏' : '登录页'
        }}</template>
      </el-table-column>
      <el-table-column label="当前图片" min-width="150">
        <template #default="{ row }">
          <img
            v-if="row.configured"
            :src="brandImageUrl(row)"
            :alt="row.label"
            class="brand-preview"
          />
          <el-tag v-else type="info" effect="plain">系统默认</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="180" fixed="right">
        <template #default="{ row }">
          <el-button
            v-if="canApi('PUT', '/api/v1/settings/branding/{slot}/image')"
            link
            type="primary"
            @click="open(row, false)"
            >更换图片</el-button
          >
          <el-button
            v-if="row.configured && canApi('POST', '/api/v1/settings/branding/{slot}/reset')"
            link
            @click="open(row, true)"
            >恢复默认</el-button
          >
        </template>
      </el-table-column>
    </el-table>

    <el-dialog
      :model-value="!!current"
      :title="(restoring ? '恢复默认 · ' : '更换图片 · ') + (current?.label || '')"
      width="min(600px, 92vw)"
      @close="close"
    >
      <StateBanner :message="error" />
      <el-form v-if="current" label-position="top" @submit.prevent="save">
        <el-form-item v-if="!restoring" label="图片" required>
          <input
            aria-label="选择品牌图片"
            type="file"
            accept="image/png,image/jpeg"
            @change="select"
          />
          <p class="muted" style="margin: 6px 0 0; font-size: 12.5px">
            支持 PNG、JPEG，最大 {{ current.maxBytes / (1024 * 1024) }} MiB。
          </p>
          <img v-if="preview" :src="preview" alt="新图片预览" class="upload-preview" />
        </el-form-item>
        <el-form-item label="变更原因" required>
          <el-input v-model="reason" placeholder="填写变更原因，2—200 字" maxlength="200" />
        </el-form-item>
        <el-button
          type="primary"
          native-type="submit"
          :loading="saving"
          :disabled="reason.trim().length < 2 || (!restoring && !file)"
          >保存</el-button
        >
      </el-form>
    </el-dialog>
  </section>
</template>

<style scoped>
.brand-section-head {
  padding-bottom: 12px;
  margin-bottom: 14px;
  border-bottom: 1px solid var(--weak-border);
}
.brand-section-head h2 {
  margin: 0;
  font-size: var(--ui-section-title-size);
  font-weight: 650;
  color: var(--text);
}
.brand-preview {
  width: 96px;
  height: 44px;
  object-fit: contain;
  display: block;
  padding: 4px;
  border-radius: 6px;
  border: 1px solid var(--border);
  background: var(--workbench-subtle);
}
.upload-preview {
  width: 100%;
  max-height: 220px;
  object-fit: contain;
  margin-top: 10px;
  padding: 8px;
  border-radius: 8px;
  border: 1px solid var(--border);
  background: var(--workbench-subtle);
}
</style>
