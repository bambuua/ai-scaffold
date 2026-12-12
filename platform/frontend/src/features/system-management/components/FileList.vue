<script setup lang="ts">
import { ref, watch } from 'vue'
import { ElMessageBox } from 'element-plus'
import PageTitleBar from '../../../shared/ui/PageTitleBar.vue'
import StateBanner from '../../../shared/ui/StateBanner.vue'
import { displayTime, utcLocalFromInput } from '../../../shared/time'
import { download, write } from '../../../shared/http/client'
import { fileList, fileNoticeReferences, upload, type FileEntry, type Notice } from '../api/system'
import { can, canApi } from '../../authorization/composables/useAccess'

const props = defineProps<{ manage?: boolean }>()
const rows = ref<FileEntry[]>([])
const page = ref(1)
const total = ref(0)
const keyword = ref('')
const mediaType = ref('')
const status = ref('')
const from = ref('')
const until = ref('')
const error = ref('')
const retrying = ref('')
const referenceFile = ref<FileEntry>()
const referencesOpen = ref(false)
const references = ref<Pick<Notice, 'id' | 'title' | 'status'>[]>([])
const referencesTotal = ref(0)
const referencesPage = ref(1)
const referencesLoading = ref(false)
const referencesError = ref('')
const noticeStatuses = {
  DRAFT: '草稿',
  PUBLISHED: '已发布',
  WITHDRAWN: '已撤回',
  EXPIRED: '已过期',
}
let referencesQuery = 0

function statusTagType(value: FileEntry['status']): 'success' | 'warning' | 'danger' | 'info' {
  if (value === 'READY') return 'success'
  if (value === 'PENDING' || value === 'DELETE_PENDING') return 'warning'
  if (value === 'FAILED') return 'danger'
  return 'info'
}

/** 只请求当前弹窗内的通知引用，忽略较早的分页响应。 */
async function loadReferences(row: FileEntry, pageNum: number) {
  const query = ++referencesQuery
  if (referenceFile.value?.id !== row.id) referencesTotal.value = 0
  referencesPage.value = pageNum
  referenceFile.value = row
  referencesOpen.value = true
  referencesLoading.value = true
  referencesError.value = ''
  references.value = []
  try {
    const result = await fileNoticeReferences(row.id, pageNum)
    if (query !== referencesQuery) return
    references.value = result.records
    referencesTotal.value = result.total
  } catch (err) {
    if (query === referencesQuery)
      referencesError.value = err instanceof Error ? err.message : '读取通知引用失败'
  } finally {
    if (query === referencesQuery) referencesLoading.value = false
  }
}
async function retryCleanup(row: FileEntry) {
  if (retrying.value) return
  retrying.value = row.id
  try {
    const { value } = await ElMessageBox.prompt('文件将重新排队，由后台执行。', '重试文件清理', {
      inputPlaceholder: '填写重试原因',
      inputValidator: (text) => (!!text?.trim() && text.trim().length <= 200) || '请输入 1—200 字',
    })
    await write('/api/v1/files/' + row.id + '/cleanup-retry', { reason: value })
    await load()
  } catch (err) {
    if (err instanceof Error) error.value = err.message
  } finally {
    retrying.value = ''
  }
}
const uploadError = ref('')
const uploading = ref(false)
const selected = ref<File>()
const operation = ref('')
const showUpload = ref(false)
const statuses = {
  PENDING: '处理中',
  READY: '可用',
  FAILED: '失败',
  DELETE_PENDING: '待清理',
  DELETED: '已删除',
}
const mediaTypes: Record<string, string> = {
  'image/png': 'PNG',
  'image/jpeg': 'JPEG',
  'image/gif': 'GIF',
  'application/pdf': 'PDF',
  'text/plain': '纯文本',
  'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet': 'XLSX',
}
let loadVersion = 0

async function load() {
  const version = ++loadVersion
  error.value = ''
  try {
    const data = await fileList(!!props.manage, page.value, {
      keyword: keyword.value,
      ...(status.value ? { status: status.value } : {}),
      ...(mediaType.value ? { mediaType: mediaType.value } : {}),
      ...(from.value ? { from: utcLocalFromInput(from.value + 'T00:00:00') } : {}),
      ...(until.value ? { until: utcLocalFromInput(until.value + 'T00:00:00') } : {}),
    })
    if (version !== loadVersion) return
    rows.value = data.records
    total.value = data.total
  } catch (err) {
    if (version === loadVersion) error.value = (err as Error).message
  }
}

function select(event: Event) {
  if (!(event.target instanceof window.HTMLInputElement)) return
  selected.value = event.target.files?.[0]
  operation.value = window.crypto.randomUUID()
  uploadError.value = ''
}

async function send() {
  if (!selected.value || uploading.value) return
  if (selected.value.size > 20 * 1024 * 1024) {
    uploadError.value = '单个文件不能超过 20 MiB'
    return
  }
  uploading.value = true
  uploadError.value = ''
  try {
    const item = await upload(selected.value, operation.value)
    if (item.status !== 'READY') {
      if (item.status === 'FAILED' || item.status === 'DELETED')
        operation.value = window.crypto.randomUUID()
      throw new Error(
        '文件当前状态：' + statuses[item.status] + '。可在列表查看，失败后可再次上传。',
      )
    }
    showUpload.value = false
    selected.value = undefined
    await load()
  } catch (err) {
    uploadError.value = (err as Error).message
  } finally {
    uploading.value = false
  }
}

async function action(row: FileEntry, remove: boolean) {
  error.value = ''
  if (remove) {
    try {
      await ElMessageBox.confirm('删除后将无法下载此文件。', '删除文件')
    } catch {
      return
    }
  }
  try {
    if (remove) {
      await write('/api/v1/me/files/' + row.id, undefined, 'DELETE')
      await load()
    } else await download('/api/v1/me/files/' + row.id + '/content', row.name)
  } catch (err) {
    error.value = (err as Error).message
  }
}

function search() {
  if (page.value === 1) void load()
  else page.value = 1
}
watch(page, load, { immediate: true })
</script>

<template>
  <section class="page-content">
    <PageTitleBar
      :title="manage ? '文件管理' : '我的文件'"
      :subtitle="
        manage
          ? '统一查看平台上传文件、通知引用关系与异步存储清理状态'
          : '管理个人上传的附件与文档资源，支持安全下载与删除'
      "
    >
      <template #actions>
        <el-button v-if="!manage" type="primary" @click="showUpload = true">上传文件</el-button>
      </template>
    </PageTitleBar>
    <div class="workbench-panel">
      <div class="workbench-filters">
        <el-input
          v-model="keyword"
          clearable
          class="filter-keyword"
          aria-label="文件名"
          placeholder="按文件名筛选"
          @clear="search"
          @keyup.enter="search"
        />
        <el-select
          v-model="mediaType"
          aria-label="文件类型"
          placeholder="全部类型"
          clearable
          class="workbench-select"
          @change="search"
        >
          <el-option v-for="(label, type) in mediaTypes" :key="type" :label="label" :value="type" />
        </el-select>
        <el-select
          v-model="status"
          aria-label="文件状态"
          placeholder="全部状态"
          clearable
          class="workbench-select"
          @change="search"
        >
          <el-option
            v-for="(label, state) in statuses"
            :key="state"
            :label="label"
            :value="state"
          />
        </el-select>
        <div class="file-date-filters">
          <label class="file-date-label"
            >创建日期起 <input v-model="from" type="date" @change="search"
          /></label>
          <label class="file-date-label"
            >创建日期止（不含当日） <input v-model="until" type="date" @change="search"
          /></label>
        </div>
        <el-button type="primary" @click="search">查询</el-button>
      </div>
      <StateBanner :message="error" show-retry @retry="load" />
      <el-table max-height="var(--ui-list-max-height)" :data="rows" row-key="id">
        <el-table-column prop="name" label="名称" min-width="180" show-overflow-tooltip />
        <el-table-column v-if="manage" label="上传账号" min-width="140">
          <template #default="{ row }">
            <span v-if="row.ownerUsername" class="code-pill">{{ row.ownerUsername }}</span>
            <span v-else class="muted">账号不可解析</span>
          </template>
        </el-table-column>
        <el-table-column prop="mediaType" label="类型" min-width="110">
          <template #default="{ row }">
            <el-tag type="info" effect="plain">{{
              mediaTypes[row.mediaType] || row.mediaType
            }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="byteSize" label="字节数" width="110" align="right">
          <template #default="{ row }">
            <span class="tabular-num">{{ row.byteSize }}</span>
          </template>
        </el-table-column>
        <el-table-column label="引用数" min-width="140">
          <template #default="{ row }">
            <span class="tabular-num">{{ row.referenceCount }}</span>
            <el-button
              v-if="
                manage &&
                row.referenceCount &&
                can('system.notice.read') &&
                canApi('GET', '/api/v1/files/{id}/notice-references')
              "
              link
              type="primary"
              style="margin-inline-start: 6px"
              @click="loadReferences(row, 1)"
              >查看通知引用</el-button
            >
          </template>
        </el-table-column>
        <el-table-column v-if="manage" label="清理记录" min-width="240">
          <template #default="{ row }">
            <div v-if="row.cleanupAttempts" class="cleanup-meta">
              <div>已尝试 {{ row.cleanupAttempts }} 次 · {{ displayTime(row.cleanupLastAt) }}</div>
              <div v-if="row.cleanupError" class="cleanup-err">存储删除失败</div>
              <div v-if="row.cleanupNextAt" class="muted">
                下次尝试 {{ displayTime(row.cleanupNextAt) }}
              </div>
              <el-button
                v-if="row.cleanupError && canApi('POST', '/api/v1/files/{id}/cleanup-retry')"
                link
                type="primary"
                :loading="retrying === row.id"
                @click="retryCleanup(row)"
                >重试清理</el-button
              >
            </div>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="上传时间" min-width="165">
          <template #default="{ row }">
            <span class="tabular-num">{{ displayTime(row.createdAt) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="105">
          <template #default="{ row }">
            <el-tag :type="statusTagType((row as FileEntry).status)" effect="plain">
              {{ statuses[(row as FileEntry).status] }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column v-if="!manage" label="操作" width="140" fixed="right">
          <template #default="{ row }">
            <el-button v-if="row.status === 'READY'" link type="primary" @click="action(row, false)"
              >下载</el-button
            >
            <el-button
              v-if="['READY', 'FAILED'].includes(row.status)"
              link
              type="danger"
              @click="action(row, true)"
              >删除</el-button
            >
          </template>
        </el-table-column>
      </el-table>
      <el-pagination
        v-model:current-page="page"
        :page-size="20"
        :total="total"
        layout="total, prev, pager, next"
      />
    </div>

    <el-dialog v-model="referencesOpen" title="通知引用" width="min(620px, 92vw)">
      <p style="margin-top: 0"><strong>{{ referenceFile?.name }}</strong></p>
      <StateBanner :message="referencesError" />
      <el-table
        v-if="!referencesError"
        v-loading="referencesLoading"
        :data="references"
        empty-text="暂无可查看的通知引用"
      >
        <el-table-column prop="title" label="通知标题" />
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag type="info" effect="plain">
              {{ noticeStatuses[row.status as Notice['status']] }}
            </el-tag>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination
        v-if="referencesTotal > 20"
        v-model:current-page="referencesPage"
        :page-size="20"
        :total="referencesTotal"
        layout="prev, pager, next"
        style="margin-top: 12px"
        @current-change="
          (pageNum: number) => referenceFile && loadReferences(referenceFile, pageNum)
        "
      />
    </el-dialog>

    <el-dialog v-model="showUpload" title="上传文件" width="min(520px, 92vw)">
      <StateBanner :message="uploadError" />
      <p class="muted" style="margin-top: 0">
        文件必选，最大 20 MiB。支持 PNG、JPEG、GIF、PDF、TXT、CSV 和 XLSX。
      </p>
      <input
        type="file"
        aria-label="选择文件"
        accept=".png,.jpg,.jpeg,.gif,.pdf,.txt,.csv,.xlsx"
        @change="select"
      />
      <template #footer>
        <el-button @click="showUpload = false">取消</el-button>
        <el-button type="primary" :disabled="!selected" :loading="uploading" @click="send"
          >上传</el-button
        >
      </template>
    </el-dialog>
  </section>
</template>

<style scoped>
.file-date-label {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: var(--muted);
}
.cleanup-meta {
  font-size: 12.5px;
  line-height: 1.5;
}
.cleanup-err {
  color: var(--badge-danger-text);
  font-weight: 500;
}
</style>
