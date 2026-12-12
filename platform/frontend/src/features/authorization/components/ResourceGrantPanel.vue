<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { request, write } from '../../../shared/http/client'
import type { Page } from '../../../shared/types/page'
import StateBanner from '../../../shared/ui/StateBanner.vue'
import { canApi } from '../composables/useAccess'
import { rolePage } from '../role-api'
import UserSelector from '../../user/components/UserSelector.vue'
import OrganizationSelector from '../../organization/components/OrganizationSelector.vue'

/** 角色侧固定主体，资源侧由业务页面固定类型和对象，编辑同一组动作。 */
const props = defineProps<{ roleId?: string; resourceId?: string; resourceType?: string }>()
const labels = { ROLE: '角色', USER: '用户', INSTITUTION: '机构', DEPARTMENT: '部门' }
type Subject = keyof typeof labels
type Definition = { code: string; name: string; actions: Record<string, string> }
type Row = {
  resourceId: string
  subjectType: Subject
  subjectId: string
  name: string
  actions: string
}
type Option = { id: string; name: string }
const base = '/api/v1/resource-grants'
const types = ref<Definition[]>([]),
  type = ref(''),
  rows = ref<Row[]>([]),
  revision = ref(0)
const definition = computed(() => types.value.find((item) => item.code === type.value))
const editable = computed(() => canApi('PUT', base))
const error = ref(''),
  busy = ref(false),
  page = ref(1),
  total = ref(0)
const editing = ref(false),
  current = ref<Row>(),
  subject = ref<Subject>('ROLE'),
  target = ref<string | null>(null)
const actions = ref<string[]>([]),
  reason = ref(''),
  review = ref(false)
const candidates = ref<Option[]>([]),
  keyword = ref(''),
  candidatePage = ref(1),
  candidateTotal = ref(0),
  picked = ref('')
const original = computed(() => current.value?.actions.split(',') || [])
const additions = computed(() => actions.value.filter((a) => !original.value.includes(a)))
const removals = computed(() => original.value.filter((a) => !actions.value.includes(a)))
const names = (codes: string[]) =>
  codes.map((code) => definition.value?.actions[code] || code).join('、') || '无'
function fail(e: unknown) {
  error.value = e instanceof Error ? e.message : '授权请求失败，请重试'
}
async function load(reset = false) {
  busy.value = true
  error.value = ''
  rows.value = []
  revision.value = 0
  try {
    if (!types.value.length) {
      types.value = await request(base + '/types')
      type.value = props.resourceType || types.value[0]?.code || ''
    }
    if (!definition.value) return
    if (reset) page.value = 1
    const q = new URLSearchParams({ type: type.value, pageNum: String(page.value), pageSize: '20' })
    if (props.roleId) q.set('roleId', props.roleId)
    else if (props.resourceId) q.set('resourceId', props.resourceId)
    const view = await request<{ page: Page<Row>; authRevision: number }>(base + '?' + q)
    rows.value = view.page.items
    total.value = view.page.total
    revision.value = view.authRevision
  } catch (e) {
    fail(e)
  } finally {
    busy.value = false
  }
}
async function search(num = 1) {
  busy.value = true
  error.value = ''
  candidatePage.value = num
  const q = { keyword: keyword.value.trim(), pageNum: num, pageSize: 20 }
  try {
    const result = props.roleId
      ? await request<Page<Option>>(
          base +
            '/candidates?' +
            new URLSearchParams({
              type: type.value,
              keyword: q.keyword,
              pageNum: String(num),
              pageSize: '20',
            }),
        )
      : await rolePage({ ...q, kind: 'CUSTOM', status: 'ENABLED' })
    candidates.value = result.items
    candidateTotal.value = result.total
  } catch (e) {
    fail(e)
  } finally {
    busy.value = false
  }
}
function choose(option?: Option) {
  target.value = option?.id ?? null
  picked.value = option?.name ?? ''
}
function begin(row?: Row) {
  error.value = ''
  current.value = row
  editing.value = true
  review.value = false
  reason.value = ''
  subject.value = row?.subjectType || 'ROLE'
  target.value = row ? (props.roleId ? row.resourceId : row.subjectId) : null
  actions.value = [...original.value]
  keyword.value = ''
  picked.value = row?.name || ''
  if (!row) void search()
}
function cancel() {
  editing.value = false
  review.value = false
  error.value = ''
}
/** 预览针对单一主体与对象，版本冲突时不自动重放授权。 */
async function save() {
  if (busy.value || !review.value || !target.value) return
  busy.value = true
  error.value = ''
  try {
    await write(
      base,
      {
        target: {
          type: type.value,
          resourceId: props.resourceId || target.value,
          subjectType: subject.value,
          subjectId: props.roleId || target.value,
        },
        actions: actions.value,
        reason: reason.value.trim(),
        createOnly: !current.value,
      },
      'PUT',
      { 'If-Match': '"' + revision.value + '"' },
    )
    ElMessage.success('资源授权已保存')
    cancel()
    await load(true)
  } catch (e) {
    fail(e)
    review.value = false
  } finally {
    busy.value = false
  }
}
onMounted(() => load())
</script>
<template>
  <section class="grant-panel" v-loading="busy">
    <StateBanner :message="error" />
    <el-button v-if="error && !editing" @click="load()">重新加载</el-button>
    <el-empty v-if="!busy && !error && !definition" description="暂无已接入实例授权的资源类型" />
    <template v-if="definition">
      <template v-if="!editing">
        <div class="grant-tools">
          <el-select v-if="roleId" v-model="type" aria-label="资源类型" @change="load(true)">
            <el-option
              v-for="item in types"
              :key="item.code"
              :value="item.code"
              :label="item.name"
            />
          </el-select>
          <strong v-else>{{ definition.name }} · 直接授权</strong>
          <el-button
            v-if="editable && (!roleId || canApi('GET', base + '/candidates'))"
            type="primary"
            :disabled="!!error"
            @click="begin()"
            >新增授权</el-button
          >
        </div>
        <el-table :data="rows" max-height="40vh" empty-text="暂无直接授权">
          <el-table-column
            prop="name"
            :label="roleId ? '资源名称' : '授权对象'"
            min-width="160"
            show-overflow-tooltip
          />
          <el-table-column v-if="!roleId" label="主体类型" width="108"
            ><template #default="{ row }">{{
              labels[row.subjectType as Subject]
            }}</template></el-table-column
          >
          <el-table-column label="授权动作" min-width="160" show-overflow-tooltip
            ><template #default="{ row }">{{
              names(row.actions.split(','))
            }}</template></el-table-column
          >
          <el-table-column v-if="editable" label="操作" width="88"
            ><template #default="{ row }"
              ><el-button link type="primary" @click="begin(row)">编辑</el-button></template
            ></el-table-column
          >
        </el-table>
        <el-pagination
          v-if="total > 20"
          v-model:current-page="page"
          :page-size="20"
          :total="total"
          layout="total,prev,pager,next"
          @current-change="load()"
        />
      </template>
      <template v-else>
        <strong>{{ current ? '编辑' : '新增' }}授权 · {{ definition.name }} {{ picked }}</strong>
        <template v-if="!review">
          <template v-if="!current">
            <el-radio-group v-if="!roleId" v-model="subject" @change="choose()">
              <el-radio-button v-for="(label, key) in labels" :key="key" :value="key">{{
                label
              }}</el-radio-button>
            </el-radio-group>
            <UserSelector
              v-if="subject === 'USER'"
              v-model="target"
              @selected="(account) => (picked = account?.displayName || '')"
            />
            <OrganizationSelector
              v-else-if="subject === 'INSTITUTION' || subject === 'DEPARTMENT'"
              :key="subject"
              v-model="target"
              :kind="subject"
              @update:model-value="picked = ''"
              @selected-nodes="(items) => (picked = items[0]?.name || '')"
            />
            <template v-else>
              <div class="grant-tools">
                <el-input
                  v-model="keyword"
                  maxlength="80"
                  clearable
                  :placeholder="roleId ? '搜索可授权资源' : '搜索角色'"
                  @keyup.enter="search()"
                /><el-button @click="search()">查询</el-button>
              </div>
              <el-table :data="candidates" max-height="24vh" empty-text="没有可选项">
                <el-table-column prop="name" label="名称" show-overflow-tooltip />
                <el-table-column label="选择" width="88"
                  ><template #default="{ row }"
                    ><el-button link type="primary" @click="choose(row)">{{
                      target === row.id ? '已选择' : '选择'
                    }}</el-button></template
                  ></el-table-column
                >
              </el-table>
              <el-pagination
                v-model:current-page="candidatePage"
                :page-size="20"
                :total="candidateTotal"
                layout="total,prev,pager,next"
                @current-change="search"
              />
            </template>
          </template>
          <el-checkbox-group v-model="actions"
            ><el-checkbox v-for="(label, code) in definition.actions" :key="code" :value="code">{{
              label
            }}</el-checkbox></el-checkbox-group
          >
          <el-input
            v-model="reason"
            placeholder="变更原因（2–200 字）"
            maxlength="200"
            show-word-limit
          />
        </template>
        <template v-else>
          <p v-if="!picked">{{ labels[subject] }} · {{ target }}</p>
          <p>新增 {{ names(additions) }} · 撤销 {{ names(removals) }}</p>
          <p>{{ reason }}</p>
          <StateBanner
            type="info"
            message="仅调整直接授权。其他授权来源仍可能生效，使用资源仍需对应接口权限。"
          />
        </template>
        <div class="grant-tools">
          <el-button @click="review ? (review = false) : cancel()">{{
            review ? '返回编辑' : '取消'
          }}</el-button>
          <el-button
            v-if="!review"
            type="primary"
            :disabled="
              !target ||
              (!current && !picked) ||
              reason.trim().length < 2 ||
              (!additions.length && !removals.length)
            "
            @click="review = true"
            >预览变更</el-button
          >
          <el-button
            v-else
            :type="removals.length ? 'danger' : 'primary'"
            :loading="busy"
            @click="save"
            >确认保存</el-button
          >
        </div>
      </template>
    </template>
  </section>
</template>
<style scoped>
.grant-panel {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 16px;
}
.grant-tools {
  display: flex;
  align-items: center;
  gap: 12px;
  justify-content: space-between;
}
.grant-tools .el-select {
  max-width: 240px;
}
</style>
