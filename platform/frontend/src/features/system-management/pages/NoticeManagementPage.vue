<script setup lang="ts">
import PageTitleBar from '../../../shared/ui/PageTitleBar.vue'
import { displayTime, parseServerTime, timeInput, utcLocalFromInput } from '../../../shared/time'
import { computed, defineAsyncComponent, ref, watch } from 'vue'
import { ElMessageBox } from 'element-plus'
import NoticeContent from '../components/NoticeContent.vue'
const NoticeEditor = defineAsyncComponent(() => import('../components/NoticeEditor.vue'))
import UserSelector from '../../user/components/UserSelector.vue'
import { user } from '../../user/api/user'
import { statusLabels, type UserAccount } from '../../user/types/user'
import { canApi } from '../../authorization/composables/useAccess'
import {
  fileList,
  noticeChange,
  noticeDetails,
  noticeList,
  type Attachment,
  type FileEntry,
  type Notice,
} from '../api/system'

const page = ref(1)
const status = ref('')
const rows = ref<Notice[]>([])
const total = ref(0)
const error = ref('')
const saveError = ref('')
const open = ref(false)
const saving = ref(false)
const form = ref({
  id: '',
  title: '',
  body: '',
  bodyFormat: 'RICH_HTML' as 'TEXT' | 'RICH_HTML',
  bodyHtml: '',
  audience: 'ALL',
  expiresAt: '',
  users: [] as string[],
  fileIds: [] as string[],
  version: 0,
})
const labels = { DRAFT: '草稿', PUBLISHED: '已发布', WITHDRAWN: '已撤回', EXPIRED: '已过期' }
const recipient = ref<string | null>(null)
const candidate = ref<UserAccount>()
const recipientProfiles = ref(new Map<string, UserAccount>())
const resolvingRecipients = ref(false)
let recipientQuery = 0
const availableFiles = ref<FileEntry[]>([])
const selectedAttachments = ref<Attachment[]>([])
const filePage = ref(1)
const fileTotal = ref(0)
const attachmentOptions = computed(() =>
  Array.from(
    new Map(
      [...selectedAttachments.value, ...availableFiles.value].map((file) => [file.id, file]),
    ).values(),
  ),
)
const selected = ref<Notice>()
const sourceNoticeId = ref('')
const draftReadOnly = computed(
  () =>
    !!selected.value &&
    (selected.value.status !== 'DRAFT' || !canApi('PATCH', '/api/v1/notices/{id}')),
)
let query = 0

function updateRich(html: string, text: string) {
  form.value.bodyHtml = html
  form.value.body = text
}

async function load() {
  const token = ++query
  error.value = ''
  try {
    const data = await noticeList(true, page.value, status.value)
    if (token !== query) return
    rows.value = data.records
    total.value = data.total
  } catch (err) {
    if (token === query) error.value = (err as Error).message
  }
}
async function loadFiles() {
  try {
    const data = await fileList(false, filePage.value)
    availableFiles.value = data.records.filter((entry) => entry.status === 'READY')
    fileTotal.value = data.total
  } catch (err) {
    saveError.value = (err as Error).message
  }
}
async function edit(row?: Notice, copy = false) {
  const lookup = ++recipientQuery
  saveError.value = ''
  recipient.value = null
  candidate.value = undefined
  recipientProfiles.value = new Map()
  resolvingRecipients.value = false
  filePage.value = 1
  try {
    const details = row ? await noticeDetails(true, row.id) : undefined
    const source = details?.notice
    sourceNoticeId.value = source?.id || ''
    selected.value = copy ? undefined : source
    selectedAttachments.value = details?.attachments || []
    form.value = {
      id: copy ? '' : source?.id || '',
      title: source?.title || '',
      body: source?.body || '',
      bodyFormat: source ? source.bodyFormat || 'TEXT' : 'RICH_HTML',
      bodyHtml: source?.bodyHtml || '',
      audience: source?.audience || 'ALL',
      expiresAt: copy ? '' : timeInput(source?.expiresAt),
      users: details?.users || [],
      fileIds: copy ? [] : details?.attachments.map((file) => file.id) || [],
      version: copy ? 0 : source?.version || 0,
    }
    open.value = true
    void resolveRecipients(form.value.users, lookup)
    await loadFiles()
  } catch (err) {
    error.value = (err as Error).message
  }
}

/** 用现有用户详情权限回显历史收件人，批次限制并发请求。 */
async function resolveRecipients(ids: string[], lookup: number) {
  if (!ids.length || !canApi('GET', '/api/v1/users/{id}')) return
  resolvingRecipients.value = true
  for (let start = 0; start < ids.length; start += 5) {
    const profiles = await Promise.allSettled(ids.slice(start, start + 5).map(user))
    if (lookup !== recipientQuery) return
    for (const profile of profiles) {
      if (profile.status === 'fulfilled')
        recipientProfiles.value.set(profile.value.id, profile.value)
    }
  }
  resolvingRecipients.value = false
}

function addUser() {
  if (
    recipient.value &&
    !form.value.users.includes(recipient.value) &&
    form.value.users.length < 100
  ) {
    form.value.users.push(recipient.value)
    if (candidate.value?.id === recipient.value)
      recipientProfiles.value.set(recipient.value, candidate.value)
  }
  recipient.value = null
  candidate.value = undefined
}
async function save() {
  if (saving.value) return
  saving.value = true
  saveError.value = ''
  const value = form.value
  try {
    await noticeChange(
      value.id ? '/' + value.id : '',
      {
        title: value.title,
        body: value.body,
        bodyFormat: value.bodyFormat,
        bodyHtml: value.bodyFormat === 'RICH_HTML' ? value.bodyHtml : null,
        audience: value.audience,
        expiresAt: value.expiresAt
          ? value.expiresAt === timeInput(selected.value?.expiresAt)
            ? selected.value?.expiresAt
            : utcLocalFromInput(value.expiresAt)
          : null,
        users: value.audience === 'TARGETED' ? value.users : [],
        fileIds: value.fileIds,
      },
      value.id ? 'PATCH' : 'POST',
      value.version,
    )
    open.value = false
    await load()
  } catch (err) {
    saveError.value = (err as Error).message
  } finally {
    saving.value = false
  }
}
const confirmation = ref<{ row: Notice; publish: boolean }>()
const transitionReason = ref('')
const transitionError = ref('')
const transitioning = ref(false)

async function transition(row: Notice, publish: boolean) {
  error.value = ''
  try {
    const details = publish ? await noticeDetails(true, row.id) : undefined
    transitionReason.value = ''
    transitionError.value = ''
    confirmation.value = { row: details?.notice ?? row, publish }
  } catch (err) {
    error.value = (err as Error).message
  }
}

async function confirmTransition() {
  const target = confirmation.value
  if (!target || transitioning.value) return
  const reason = transitionReason.value.trim()
  if (!target.publish && (!reason || reason.length > 200)) {
    transitionError.value = '请输入 1—200 字撤回原因。'
    return
  }
  transitioning.value = true
  transitionError.value = ''
  try {
    await noticeChange(
      '/' + target.row.id + (target.publish ? '/publish' : '/withdraw'),
      target.publish ? undefined : { reason },
      'POST',
      target.row.version,
    )
    confirmation.value = undefined
    window.dispatchEvent(new Event('notice-unread-changed'))
    await load()
  } catch (err) {
    transitionError.value = (err as Error).message
  } finally {
    transitioning.value = false
  }
}

async function removeWithdrawn(row: Notice) {
  error.value = ''
  try {
    const details = await noticeDetails(true, row.id)
    const { value } = await ElMessageBox.prompt(
      '将解除 ' + details.attachments.length + ' 个附件引用。文件仍由所有者在我的文件中维护。',
      '删除通知 · ' + row.title,
      {
        confirmButtonText: '删除通知',
        inputPlaceholder: '填写删除原因',
        inputValidator: (text) =>
          (!!text?.trim() && text.trim().length <= 200) || '请输入 1—200 字',
      },
    )
    await noticeChange('/' + row.id, { reason: value }, 'DELETE', details.notice.version)
    await load()
  } catch (err) {
    if (err instanceof Error) error.value = err.message
  }
}
function state(row: Notice) {
  return row.status === 'PUBLISHED' &&
    row.expiresAt &&
    parseServerTime(row.expiresAt).getTime() <= Date.now()
    ? 'EXPIRED'
    : row.status
}

watch(
  status,
  () => {
    page.value = 1
  },
  { flush: 'sync' },
)
watch([status, page], load, { immediate: true })
watch(filePage, loadFiles)
</script>

<template>
  <section>
    <PageTitleBar title="通知管理">
      <template #actions>
        <el-button v-if="canApi('POST', '/api/v1/notices')" type="primary" @click="edit()"
        >创建草稿</el-button
      >
      </template>
    </PageTitleBar>
    <div class="workbench-panel">
      <div class="workbench-filters">
        <el-select
          v-model="status"
          aria-label="通知状态"
          class="workbench-select"
          :empty-values="[null, undefined]"
        >
          <el-option value="" label="全部状态" />
          <el-option v-for="(label, key) in labels" :key="key" :value="key" :label="label" />
        </el-select>
      </div>
      <el-alert v-if="error" :title="error" type="error" :closable="false" />
      <el-button v-if="error" @click="load">重试</el-button>
      <el-table max-height="var(--ui-list-max-height)" :data="rows" row-key="id">
        <el-table-column prop="title" label="标题" />
        <el-table-column label="收件范围"
          ><template #default="{ row }">{{
            row.audience === 'ALL' ? '全体有效账号' : '指定用户'
          }}</template></el-table-column
        >
        <el-table-column label="状态"
          ><template #default="{ row }">{{ labels[state(row)] }}</template></el-table-column
        >
        <el-table-column label="截止时间"
          ><template #default="{ row }">{{ displayTime(row.expiresAt) }}</template></el-table-column
        >
        <el-table-column label="操作" width="245">
          <template #default="{ row }">
            <el-button link type="primary" @click="edit(row)">{{
              row.status === 'DRAFT' && canApi('PATCH', '/api/v1/notices/{id}') ? '编辑' : '查看'
            }}</el-button>
            <el-button
              v-if="row.status === 'DRAFT' && canApi('POST', '/api/v1/notices/{id}/publish')"
              link
              type="primary"
              @click="transition(row, true)"
              >发布</el-button
            >
            <el-button
              v-if="row.status === 'PUBLISHED' && canApi('POST', '/api/v1/notices/{id}/withdraw')"
              link
              type="danger"
              @click="transition(row, false)"
              >撤回</el-button
            >
            <el-button
              v-if="row.status === 'WITHDRAWN' && canApi('DELETE', '/api/v1/notices/{id}')"
              link
              type="danger"
              @click="removeWithdrawn(row)"
              >删除</el-button
            >
            <el-button
              v-if="row.status !== 'DRAFT' && canApi('POST', '/api/v1/notices')"
              link
              @click="edit(row, true)"
              >复制草稿</el-button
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
    <el-dialog
      v-model="open"
      :title="selected?.title || '通知草稿'"
      width="min(740px, 94vw)"
      destroy-on-close
    >
      <el-alert v-if="saveError" :title="saveError" type="error" :closable="false" />
      <el-form label-position="top" :disabled="draftReadOnly" @submit.prevent="save">
        <el-form-item label="标题" required
          ><el-input v-model="form.title" maxlength="120" show-word-limit
        /></el-form-item>
        <el-form-item label="正文" required>
          <NoticeContent
            v-if="draftReadOnly"
            :content="form"
            :image-base="'/api/v1/notices/' + form.id + '/images/'"
          />
          <NoticeEditor
            v-else-if="form.bodyFormat === 'RICH_HTML'"
            :key="form.id"
            :html="form.bodyHtml"
            :text="form.body"
            :notice-id="sourceNoticeId"
            :disabled="saving"
            @change="updateRich"
          />
          <template v-else>
            <el-input
              v-model="form.body"
              type="textarea"
              :rows="5"
              maxlength="5000"
              show-word-limit
            />
            <el-button text @click="form.bodyFormat = 'RICH_HTML'">转换为富文本</el-button>
          </template>
        </el-form-item>
        <el-form-item label="收件范围" required>
          <el-radio-group v-model="form.audience">
            <el-radio value="ALL">全体有效账号</el-radio
            ><el-radio value="TARGETED">指定用户</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="form.audience === 'TARGETED'" label="收件人（最多 100 人）" required>
          <template v-if="canApi('GET', '/api/v1/users')">
            <UserSelector v-model="recipient" @selected="candidate = $event" />
            <el-button
              :disabled="!recipient || form.users.includes(recipient) || form.users.length >= 100"
              @click="addUser"
              >加入</el-button
            >
          </template>
          <div v-else>选择新收件人需要用户列表查询权限及相应数据范围。</div>
          <ul>
            <li v-for="id in form.users" :key="id">
              <template v-if="recipientProfiles.get(id)">
                {{ recipientProfiles.get(id)?.displayName }} ·
                {{ recipientProfiles.get(id)?.username }} ·
                {{ recipientProfiles.get(id)?.institutionName || '机构名称不可用' }}
                <template v-if="recipientProfiles.get(id)?.departmentName">
                  / {{ recipientProfiles.get(id)?.departmentName }}
                </template>
                · {{ statusLabels[recipientProfiles.get(id)!.status] }}
              </template>
              <span v-else>{{
                resolvingRecipients ? '正在读取收件人' : '收件人详情不可查看'
              }}</span>
              <el-button link @click="form.users = form.users.filter((value) => value !== id)"
                >移除</el-button
              >
            </li>
          </ul>
        </el-form-item>
        <el-form-item label="截止时间（可空）">
          <el-input v-model="form.expiresAt" type="datetime-local" :step="1" />
        </el-form-item>
        <el-form-item label="附件（最多 20 个）">
          <el-select
            v-model="form.fileIds"
            multiple
            :multiple-limit="20"
            placeholder="选择已就绪的个人文件"
          >
            <el-option
              v-for="file in attachmentOptions"
              :key="file.id"
              :label="file.name"
              :value="file.id"
            />
            <template #footer>
              <el-pagination
                v-model:current-page="filePage"
                :page-size="20"
                :total="fileTotal"
                layout="prev, pager, next"
              />
            </template>
          </el-select>
        </el-form-item>
        <el-button
          v-if="
            !selected || (selected.status === 'DRAFT' && canApi('PATCH', '/api/v1/notices/{id}'))
          "
          type="primary"
          native-type="submit"
          :loading="saving"
          :disabled="
            !form.title.trim() ||
            !form.body.trim() ||
            form.body.length > 5000 ||
            (form.audience === 'TARGETED' && !form.users.length)
          "
          >保存草稿</el-button
        >
      </el-form>
    </el-dialog>
    <el-dialog
      :model-value="!!confirmation"
      :title="confirmation?.publish ? '发布预览' : '撤回通知'"
      width="min(560px, 94vw)"
      :before-close="
        (done: () => void) => {
          if (!transitioning) done()
        }
      "
      @update:model-value="
        (open: boolean) => {
          if (!open) confirmation = undefined
        }
      "
    >
      <template v-if="confirmation">
        <strong class="transition-title">{{ confirmation.row.title }}</strong>
        <div v-if="confirmation.publish" class="transition-preview">
          <NoticeContent
            :content="confirmation.row"
            :image-base="'/api/v1/notices/' + confirmation.row.id + '/images/'"
          />
        </div>
        <el-form v-else label-position="top" @submit.prevent="confirmTransition">
          <p>撤回后，收件人将无法查看这条通知及其附件。</p>
          <el-form-item label="撤回原因" required>
            <el-input
              v-model="transitionReason"
              type="textarea"
              :rows="3"
              maxlength="200"
              show-word-limit
            />
          </el-form-item>
        </el-form>
        <el-alert v-if="transitionError" :title="transitionError" type="error" :closable="false" />
      </template>
      <template #footer>
        <el-button :disabled="transitioning" @click="confirmation = undefined">取消</el-button>
        <el-button
          :type="confirmation?.publish ? 'primary' : 'danger'"
          :loading="transitioning"
          @click="confirmTransition"
          >{{ confirmation?.publish ? '确认发布' : '确认撤回' }}</el-button
        >
      </template>
    </el-dialog>
  </section>
</template>

<style scoped>
.transition-title,
.transition-preview {
  overflow-wrap: anywhere;
}
.transition-preview {
  margin-top: 12px;
  padding: 12px;
  background: var(--workbench-subtle);
  border-radius: var(--workbench-radius);
  white-space: pre-wrap;
}
</style>
