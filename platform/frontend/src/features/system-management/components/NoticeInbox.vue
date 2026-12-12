<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { Bell, Document, Download } from '@element-plus/icons-vue'
import { useRoute } from 'vue-router'
import PageTitleBar from '../../../shared/ui/PageTitleBar.vue'
import StateBanner from '../../../shared/ui/StateBanner.vue'
import { displayTime } from '../../../shared/time'
import { download, request, write } from '../../../shared/http/client'
import { noticeDetails, noticeList, type Notice, type NoticeDetails } from '../api/system'
import NoticeContent from './NoticeContent.vue'

const unreadOnly = ref<'all' | 'unread'>('all')
const rows = ref<Notice[]>([])
const page = ref(1)
const total = ref(0)
const unread = ref(0)
const error = ref('')
const details = ref<NoticeDetails>()
const dialog = ref(false)
const detailError = ref('')
const saving = ref(false)
const route = useRoute()
const readState = computed(
  () => rows.value.find((row) => row.id === details.value?.notice.id)?.read,
)
let query = 0
let detailQuery = 0
async function load() {
  const token = ++query
  error.value = ''
  try {
    const [data, count] = await Promise.all([
      noticeList(false, page.value, String(unreadOnly.value === 'unread')),
      request<{ count: number }>('/api/v1/me/notices/unread-count'),
    ])
    if (token !== query) return
    rows.value = data.records
    total.value = data.total
    unread.value = count.count
  } catch (err) {
    if (token === query) error.value = (err as Error).message
  }
}
async function view(id: string) {
  const token = ++detailQuery
  error.value = ''
  try {
    const value = await noticeDetails(false, id)
    if (token !== detailQuery) return
    detailError.value = ''
    details.value = value
    dialog.value = true
  } catch (err) {
    if (token === detailQuery) error.value = (err as Error).message
  }
}
async function markRead() {
  if (!details.value || saving.value) return
  saving.value = true
  detailError.value = ''
  try {
    await write('/api/v1/me/notices/' + details.value.notice.id + '/read', undefined, 'PUT')
    window.dispatchEvent(new Event('notice-unread-changed'))
    dialog.value = false
    await load()
  } catch (err) {
    detailError.value = (err as Error).message
  } finally {
    saving.value = false
  }
}
async function attachment(id: string, name: string) {
  if (!details.value) return
  detailError.value = ''
  try {
    await download('/api/v1/me/notices/' + details.value.notice.id + '/attachments/' + id, name)
  } catch (err) {
    detailError.value = (err as Error).message
  }
}
const bytes = new Intl.NumberFormat('zh-CN', { maximumFractionDigits: 1 })
function fileSize(size: number) {
  if (size >= 1024 * 1024) return bytes.format(size / (1024 * 1024)) + ' MB'
  if (size >= 1024) return bytes.format(size / 1024) + ' KB'
  return bytes.format(size) + ' B'
}
watch(
  unreadOnly,
  () => {
    page.value = 1
  },
  { flush: 'sync' },
)
watch([page, unreadOnly], load, { immediate: true })
watch(
  () => route.query.notice,
  (id) => {
    if (typeof id === 'string' && /^[0-9a-f-]{36}$/i.test(id)) void view(id)
  },
  { immediate: true },
)
</script>

<template>
  <section class="page-content">
    <PageTitleBar
      title="站内通知"
      subtitle="查看平台发布的系统公告与个人定向通知，支持附件下载与已读确认"
    />
    <div class="workbench-panel">
      <div class="workbench-filters">
        <el-select v-model="unreadOnly" class="workbench-select" aria-label="通知已读状态">
          <el-option label="全部通知" value="all" />
          <el-option :label="'仅显示未读（' + unread + '）'" value="unread" />
        </el-select>
      </div>
      <StateBanner :message="error" show-retry @retry="load" />
      <el-table
        max-height="var(--ui-list-max-height)"
        :data="rows"
        row-key="id"
        empty-text="暂无通知"
      >
        <el-table-column prop="title" label="标题" min-width="220" show-overflow-tooltip />
        <el-table-column label="发布时间" width="180">
          <template #default="{ row }">
            <span class="tabular-num">{{ displayTime(row.publishedAt) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="row.read ? 'info' : 'primary'" effect="plain">
              {{ row.read ? '已读' : '未读' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="90" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="view(row.id)">查看</el-button>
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

    <el-dialog v-model="dialog" :title="details?.notice.title" width="min(640px, 94vw)">
      <template #header="{ titleId }">
        <div v-if="details" class="notice-heading">
          <span class="notice-symbol" aria-hidden="true"
            ><el-icon><Bell /></el-icon
          ></span>
          <div class="notice-heading-text">
            <span class="notice-category">站内通知</span>
            <h2 :id="titleId">{{ details.notice.title }}</h2>
            <div class="notice-meta">
              <span v-if="details.notice.publishedAt" class="tabular-num"
                >发布于 {{ displayTime(details.notice.publishedAt) }}</span
              >
              <el-tag
                v-if="readState !== undefined"
                :type="readState ? 'info' : 'primary'"
                size="small"
                effect="plain"
              >
                {{ readState ? '已读' : '未读' }}
              </el-tag>
            </div>
          </div>
        </div>
      </template>
      <article v-if="details" class="notice-article">
        <StateBanner :message="detailError" />
        <div class="notice-body">
          <NoticeContent
            :content="details.notice"
            :image-base="'/api/v1/me/notices/' + details.notice.id + '/images/'"
          />
        </div>
        <section v-if="details.attachments.length" class="notice-attachments" aria-label="附件">
          <h3>
            附件 <span>{{ details.attachments.length }}</span>
          </h3>
          <ul>
            <li v-for="file in details.attachments" :key="file.id">
              <span class="attachment-symbol" aria-hidden="true"
                ><el-icon><Document /></el-icon
              ></span>
              <div class="attachment-info">
                <strong>{{ file.name }}</strong>
                <span>{{ fileSize(file.byteSize) }}</span>
              </div>
              <el-button
                :icon="Download"
                :aria-label="'下载 ' + file.name"
                @click="attachment(file.id, file.name)"
                >下载</el-button
              >
            </li>
          </ul>
        </section>
      </article>
      <template #footer>
        <div class="notice-footer">
          <el-button @click="dialog = false">关闭</el-button>
          <el-button v-if="readState !== true" type="primary" :loading="saving" @click="markRead"
            >标记已读</el-button
          >
        </div>
      </template>
    </el-dialog>
  </section>
</template>

<style scoped>
.notice-heading {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  padding: 2px 20px 12px 0;
  border-bottom: 1px solid var(--border);
}
.notice-symbol,
.attachment-symbol {
  display: grid;
  flex: none;
  place-items: center;
  width: 38px;
  height: 38px;
  border-radius: var(--workbench-radius);
  color: var(--el-color-primary);
  background: var(--workbench-selected);
  font-size: 20px;
}
.notice-heading-text,
.attachment-info {
  min-width: 0;
}
.notice-category,
.notice-meta,
.attachment-info span {
  color: var(--muted);
  font-size: var(--ui-caption-size);
}
.notice-heading h2 {
  margin: 2px 0 6px;
  color: var(--text);
  font-size: 19px;
  line-height: 1.35;
  overflow-wrap: anywhere;
}
.notice-meta,
.notice-footer {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--workbench-gap);
}
.notice-article {
  display: grid;
  gap: var(--workbench-section-gap);
}
.notice-body {
  padding: 12px 14px;
  border-radius: var(--workbench-radius);
  background: var(--workbench-subtle);
  color: var(--text);
  font-size: 14px;
  line-height: 1.75;
  overflow-wrap: anywhere;
}
.notice-attachments h3 {
  margin: 0 0 8px;
  font-size: var(--ui-text-size);
}
.notice-attachments h3 span {
  margin-inline-start: 4px;
  color: var(--muted);
  font-weight: normal;
}
.notice-attachments ul {
  display: grid;
  gap: 6px;
  padding: 0;
  margin: 0;
  list-style: none;
}
.notice-attachments li {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto;
  align-items: center;
  gap: var(--workbench-gap);
  padding: 8px;
  border: 1px solid var(--border);
  border-radius: var(--workbench-radius);
}
.attachment-symbol {
  width: 30px;
  height: 30px;
  font-size: 16px;
}
.attachment-info > * {
  display: block;
  overflow-wrap: anywhere;
}
.notice-footer {
  justify-content: flex-end;
}
.notice-footer .el-button + .el-button {
  margin-left: 0;
}
</style>
