<script setup lang="ts">
import PageTitleBar from '../../../shared/ui/PageTitleBar.vue'
import { displayTime } from '../../../shared/time'
import { onMounted, ref } from 'vue'
import { request, write } from '../../../shared/http/client'
import { canApi } from '../../authorization/composables/useAccess'
import BrandSettings from '../components/BrandSettings.vue'

interface Setting {
  key: string
  label: string
  description: string
  module: string
  effectiveWhen: string
  value: string
  defaultValue: string
  maxLength: number
  version: number
  updatedAt: string | null
  updatedBy: string | null
}

const rows = ref<Setting[]>([])
const error = ref('')
const edit = ref<Setting>()
const value = ref('')
const reason = ref('')
const reset = ref(false)
const saving = ref(false)
const saveError = ref('')

async function load() {
  error.value = ''
  try {
    rows.value = await request<Setting[]>('/api/v1/settings')
  } catch (err) {
    error.value = (err as Error).message
  }
}

function open(row: Setting, restore: boolean) {
  edit.value = row
  value.value = restore ? row.defaultValue : row.value
  reason.value = ''
  reset.value = restore
  saveError.value = ''
}

async function save() {
  const row = edit.value
  if (!row || saving.value) return
  saving.value = true
  saveError.value = ''
  try {
    const path = '/api/v1/settings/' + encodeURIComponent(row.key)
    await write(
      reset.value ? path + '/reset' : path,
      { value: value.value, reason: reason.value },
      reset.value ? 'POST' : 'PATCH',
      { 'If-Match': '"' + row.version + '"' },
    )
    edit.value = undefined
    window.dispatchEvent(new Event('app-display-changed'))
    await load()
  } catch (err) {
    saveError.value = (err as Error).message
  } finally {
    saving.value = false
  }
}

onMounted(load)
</script>

<template>
  <section>
    <PageTitleBar title="系统配置" />
    <div class="workbench-panel">
      <el-alert v-if="error" :title="error" type="error" :closable="false" />
      <el-button v-if="error" @click="load">重试</el-button>
      <el-table max-height="var(--ui-list-max-height)" :data="rows" row-key="key">
        <el-table-column prop="label" label="配置项" />
        <el-table-column prop="module" label="所属模块" />
        <el-table-column prop="description" label="用途" />
        <el-table-column prop="effectiveWhen" label="生效时点" />
        <el-table-column prop="value" label="当前值" />
        <el-table-column prop="defaultValue" label="默认值" />
        <el-table-column label="更新时间"
          ><template #default="{ row }">{{ displayTime(row.updatedAt) }}</template></el-table-column
        >
        <el-table-column prop="updatedBy" label="更新主体" />
        <el-table-column label="操作" width="210">
          <template #default="{ row }">
            <el-button
              v-if="canApi('PATCH', '/api/v1/settings/{key}')"
              link
              type="primary"
              @click="open(row, false)"
              >编辑</el-button
            >
            <el-button
              v-if="canApi('POST', '/api/v1/settings/{key}/reset')"
              link
              @click="open(row, true)"
              >恢复默认</el-button
            >
          </template>
        </el-table-column>
      </el-table>
    </div>
    <el-dialog
      :model-value="!!edit"
      :title="reset ? '恢复默认值' : '编辑配置'"
      width="min(520px, 92vw)"
      @update:model-value="
        (show: boolean) => {
          if (!show) edit = undefined
        }
      "
    >
      <el-alert v-if="saveError" :title="saveError" type="error" :closable="false" />
      <el-form label-position="top" @submit.prevent="save">
        <p>{{ edit?.label }}，现值：{{ edit?.value || '空' }}</p>
        <el-form-item :label="reset ? '恢复为' : '新值'" :required="edit?.key === 'platform.name'">
          <el-input
            v-model="value"
            :readonly="reset"
            :maxlength="edit?.maxLength"
            show-word-limit
          />
        </el-form-item>
        <el-form-item label="变更原因" required>
          <el-input v-model="reason" placeholder="填写变更原因，2—200 字" maxlength="200" />
        </el-form-item>
        <el-button
          type="primary"
          native-type="submit"
          :loading="saving"
          :disabled="reason.trim().length < 2"
          >保存</el-button
        >
      </el-form>
    </el-dialog>
    <BrandSettings />
  </section>
</template>
