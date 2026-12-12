<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import ScopeMemberTable from './ScopeMemberTable.vue'
import StateBanner from '../../../shared/ui/StateBanner.vue'
import { request, write } from '../../../shared/http/client'
import OrganizationSelector from '../../organization/components/OrganizationSelector.vue'
import UserSelector from '../../user/components/UserSelector.vue'
import UserTablePicker from '../../user/components/UserTablePicker.vue'
import type { UserAccount } from '../../user/types/user'

type Resource = 'INSTITUTION' | 'DEPARTMENT' | 'USER'
type Kind =
  'SELF' | 'OWN_INSTITUTION' | 'OWN_DEPARTMENT' | 'INSTITUTION' | 'DEPARTMENT' | 'INSTANCE'
interface Rule {
  resourceType: Resource
  scopeKind: Kind
  anchorId: string
  includeDescendants: boolean
}
interface Snapshot {
  maxRules: number
  rules: Rule[]
  authRevision: number
  anchorNames: Record<string, string>
  grantedEndpoints: Partial<Record<Resource, string[]>>
  openTypes: Resource[]
  resourceTypes: Record<Resource, string>
}

const props = defineProps<{ roleId: string; editable: boolean; canReadMembers: boolean }>()
const endpoint = `/api/v1/roles/${props.roleId}/data-scopes`
const snapshot = ref<Snapshot>()
const rules = ref<Rule[]>([])
const maxRules = computed(() => snapshot.value?.maxRules ?? 200)
const openTypes = ref<Resource[]>([])
const reason = ref('')
const error = ref('')
const busy = ref(false)

const preview = ref(false)
const exampleUser = ref<string | null>(null)
const previewType = ref<Resource>('INSTITUTION')
const sample = ref<{ items: { id: string; name: string }[]; total: number }>()
const samplePage = ref(1)
const sampleError = ref('')
const selectedUsers = ref<UserAccount[]>([])
const organizationIds = ref<string[]>([])
const applicableResources = ref<Resource[]>([])
const kind = ref<Kind | 'OPEN'>('OWN_INSTITUTION')
const descendants = ref(false)
const resources = computed(
  () => snapshot.value?.resourceTypes || { INSTITUTION: '机构', DEPARTMENT: '部门', USER: '用户' },
)
const kinds = {
  SELF: '仅本人',
  OWN_INSTITUTION: '本人所属机构',
  OWN_DEPARTMENT: '本人所属部门',
  INSTITUTION: '指定机构',
  DEPARTMENT: '指定部门',
  INSTANCE: '指定用户',
}
const choices = { ...kinds, OPEN: '开放读取' }
const ruleFilter = ref<Resource | ''>('')
const rulePage = ref(1)
const rulePageSize = 10
const configuredRules = computed(() => [
  ...openTypes.value.map((resourceType) => ({ resourceType, scopeKind: 'OPEN' as const })),
  ...rules.value,
])
type Entry = (typeof configuredRules.value)[number]
const draftNames = ref<Record<string, string>>({})
const anchorName = (rule: Rule) =>
  snapshot.value?.anchorNames[rule.anchorId] || draftNames.value[rule.anchorId] || rule.anchorId
const detail = ref<Rule[]>([])

// 仅合并展示，级联和非级联范围必须分开，保存及差异比较仍逐条处理。
const matchingRules = computed(() => {
  const groups = new Map<string, { id: string; first: Entry; members: Rule[] }>()
  for (const rule of configuredRules.value) {
    if (ruleFilter.value && rule.resourceType !== ruleFilter.value) continue
    const id = [
      rule.resourceType,
      rule.scopeKind,
      rule.scopeKind !== 'OPEN' && rule.includeDescendants,
    ].join(':')
    if (!groups.has(id)) groups.set(id, { id, first: rule, members: [] })
    if (rule.scopeKind !== 'OPEN' && rule.anchorId) groups.get(id)!.members.push(rule)
  }
  return [...groups.values()]
})

const members = computed(() => detail.value.map((r) => ({ id: r.anchorId, name: anchorName(r) })))
const savedKeys = computed(() => new Set(snapshot.value?.rules.map(key)))
const excluded = computed(() =>
  removed.value
    .filter(
      (r) =>
        r.resourceType === detail.value[0]?.resourceType &&
        r.scopeKind === detail.value[0]?.scopeKind &&
        r.includeDescendants === detail.value[0]?.includeDescendants,
    )
    .map((r) => r.anchorId),
)
/** 完整分组键参与删除，保留其他资源和级联条件下的同一对象。 */
function confirmMembers(ids: string[]) {
  const targets = new Set(detail.value.filter((r) => ids.includes(r.anchorId)).map(key))
  rules.value = rules.value.filter((r) => !targets.has(key(r)))
  detail.value = []
}
const visibleRules = computed(() =>
  matchingRules.value.slice((rulePage.value - 1) * rulePageSize, rulePage.value * rulePageSize),
)
watch(
  () => matchingRules.value.length,
  (total) => {
    rulePage.value = Math.min(rulePage.value, Math.max(1, Math.ceil(total / rulePageSize)))
  },
)
const allowChildren = computed(() => !['SELF', 'INSTANCE', 'OPEN'].includes(kind.value))
const key = (r: Rule) => [r.resourceType, r.scopeKind, r.anchorId, r.includeDescendants].join(':')
const added = computed(() =>
  rules.value.filter((r) => !snapshot.value?.rules.some((p) => key(p) === key(r))),
)
const removed = computed(
  () => snapshot.value?.rules.filter((r) => !rules.value.some((p) => key(p) === key(r))) || [],
)
const openAdded = computed(() =>
  openTypes.value.filter((type) => !snapshot.value?.openTypes.includes(type)),
)
const openRemoved = computed(
  () => snapshot.value?.openTypes.filter((type) => !openTypes.value.includes(type)) || [],
)
function resetTarget() {
  selectedUsers.value = []
  organizationIds.value = []
  descendants.value = false
}
/** 展开为现有原子规则，避免修改存量规则或扩大已保存的资源集合。 */
function add() {
  const scopeKind = kind.value
  if (!applicableResources.value.length) {
    error.value = '请至少选择一种适用资源'
    return
  }
  if (scopeKind === 'OPEN') {
    const additions = applicableResources.value.filter((type) => !openTypes.value.includes(type))
    if (!additions.length) {
      error.value = '所选资源已配置开放读取'
      return
    }
    openTypes.value = [...openTypes.value, ...additions]
    applicableResources.value = []
    error.value = ''
    return
  }
  const anchors =
    scopeKind === 'INSTANCE'
      ? selectedUsers.value.map((account) => account.id)
      : scopeKind === 'INSTITUTION' || scopeKind === 'DEPARTMENT'
        ? organizationIds.value
        : ['']
  if (!anchors.length) {
    error.value = '请选择范围对象'
    return
  }
  const existing = new Set(rules.value.map(key))
  const candidates = applicableResources.value
    .flatMap((resourceType) =>
      [...new Set(anchors)].map((anchorId): Rule => ({
        resourceType,
        scopeKind,
        anchorId,
        includeDescendants: allowChildren.value && descendants.value,
      })),
    )
    .filter((rule) => !existing.has(key(rule)))
  if (!candidates.length || rules.value.length + candidates.length > maxRules.value) {
    error.value = candidates.length
      ? '本次新增 ' +
        candidates.length +
        ' 条，剩余可用 ' +
        (maxRules.value - rules.value.length) +
        ' 条，请缩小选择范围'
      : '所选范围规则已存在'
    return
  }
  error.value = ''
  for (const user of selectedUsers.value)
    draftNames.value[user.id] = user.displayName + ' · ' + user.username
  rules.value = [...rules.value, ...candidates]
  resetTarget()
  applicableResources.value = []
}
function removeRule(rule: (typeof configuredRules.value)[number]) {
  if (rule.scopeKind === 'OPEN')
    openTypes.value = openTypes.value.filter((type) => type !== rule.resourceType)
  else rules.value = rules.value.filter((item) => key(item) !== key(rule))
}
async function load() {
  busy.value = true
  try {
    snapshot.value = await request<Snapshot>(endpoint)
    rules.value = [...snapshot.value.rules]
    openTypes.value = [...snapshot.value.openTypes]
  } catch (e) {
    error.value = e instanceof Error ? e.message : '数据范围读取失败'
  } finally {
    busy.value = false
  }
}
function review() {
  if (reason.value.trim().length < 2) {
    error.value = '请填写至少2字的变更原因'
    return
  }
  error.value = ''
  previewType.value =
    added.value[0]?.resourceType ??
    openAdded.value[0] ??
    removed.value[0]?.resourceType ??
    openRemoved.value[0] ??
    'INSTITUTION'
  sample.value = undefined
  sampleError.value = ''
  samplePage.value = 1
  preview.value = true
}
/** 用当前草稿预览资源，验证请求不写入角色。 */
async function previewObjects(pageNum = 1) {
  sampleError.value = ''
  sample.value = undefined
  try {
    sample.value = await write(endpoint + '/preview', {
      resourceType: previewType.value,
      rules: rules.value,
      exampleUserId: exampleUser.value,
      pageNum,
      pageSize: 10,
      open: openTypes.value.includes(previewType.value),
    })
    samplePage.value = pageNum
  } catch (e) {
    sampleError.value = e instanceof Error ? e.message : '示例对象读取失败'
  }
}
async function save() {
  if (!snapshot.value) return

  busy.value = true
  try {
    await write(
      endpoint,
      { rules: rules.value, openTypes: openTypes.value, reason: reason.value.trim() },
      'PUT',
      {
        'If-Match': `"${snapshot.value.authRevision}"`,
      },
    )
    preview.value = false
    reason.value = ''
    ElMessage.success('数据范围已保存')
    await load()
  } catch (e) {
    preview.value = false
    error.value = e instanceof Error ? e.message : '保存失败，草稿已保留'
  } finally {
    busy.value = false
  }
}
const summary = (rule: Rule) =>
  `${resources.value[rule.resourceType]} · ${kinds[rule.scopeKind]}${rule.anchorId ? ' · ' + anchorName(rule) : ''}${rule.includeDescendants ? ' · 包含下级' : ''}`
onMounted(load)
</script>

<template>
  <ScopeMemberTable
    v-if="detail[0] && snapshot"
    :title="
      resources[detail[0].resourceType] +
      ' · ' +
      kinds[detail[0].scopeKind] +
      (detail[0].includeDescendants ? ' · 包含下级' : '')
    "
    :endpoint="endpoint"
    :remote="canReadMembers && detail.every((r) => savedKeys.has(key(r)))"
    :editable="editable"
    :members="members"
    :group="detail[0]"
    :revision="snapshot.authRevision"
    :excluded="excluded"
    @cancel="detail = []"
    @confirm="confirmMembers"
  />
  <section v-else v-loading="busy" class="scope-root">
    <StateBanner
      type="info"
      message="数据范围只应用于该角色已获授权的查询接口。开放读取允许查询对应资源类型的全部数据。"
    />
    <StateBanner :message="error" />

    <div class="scope-section">
      <div class="scope-rule-heading">
        <h3>已配置范围规则</h3>
        <span>已用 {{ rules.length }} / {{ maxRules }} 条</span>
        <el-select v-model="ruleFilter" aria-label="按资源筛选规则" @change="rulePage = 1">
          <el-option label="全部资源" value="" />
          <el-option
            v-for="(label, value) in resources"
            :key="value"
            :label="label"
            :value="value"
          />
        </el-select>
      </div>
      <el-table
        :data="visibleRules"
        row-key="id"
        :empty-text="ruleFilter ? '该资源暂无范围规则' : '未配置任何数据范围'"
      >
        <el-table-column label="资源与范围" min-width="320">
          <template #default="{ row }">
            <div class="scope-line">
              <span
                >{{ resources[row.first.resourceType as Resource] }} ·
                {{ choices[row.first.scopeKind as keyof typeof choices]
                }}{{ row.first.includeDescendants ? ' · 包含下级' : '' }}</span
              >
              <span
                v-if="row.members.length"
                class="scope-names"
                :title="row.members.slice(0, 2).map(anchorName).join('、')"
                >{{ row.members.slice(0, 2).map(anchorName).join('、')
                }}{{ row.members.length > 2 ? '…' : '' }}</span
              >
            </div>
            <small
              v-if="row.first.scopeKind !== 'OPEN' && openTypes.includes(row.first.resourceType)"
              class="scope-rule-note"
            >
              开放读取生效时，此规则不限制查询。移除开放读取并保存后，此规则恢复生效。
            </small>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="112">
          <template #default="{ row }">
            <el-button
              v-if="row.members.length > 1"
              link
              type="primary"
              @click="detail = row.members"
              >明细 ({{ row.members.length }})</el-button
            >
            <el-button v-else-if="editable" link type="danger" @click="removeRule(row.first)"
              >移除</el-button
            >
            <span v-else>—</span>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination
        v-if="matchingRules.length > rulePageSize"
        v-model:current-page="rulePage"
        layout="total, prev, pager, next"
        :page-size="rulePageSize"
        :total="matchingRules.length"
      />
    </div>

    <el-form v-if="editable && snapshot" label-position="top" class="scope-section" @submit.prevent>
      <h3>新增范围规则并提交</h3>
      <div class="scope-form-grid">
        <el-form-item label="范围规则">
          <el-select v-model="kind" @change="resetTarget">
            <el-option
              v-for="(label, value) in choices"
              :key="value"
              :label="label"
              :value="value"
            />
          </el-select>
        </el-form-item>
        <el-form-item
          v-if="kind === 'INSTITUTION' || kind === 'DEPARTMENT'"
          :label="kind === 'INSTITUTION' ? '选择机构' : '选择部门'"
          required
        >
          <OrganizationSelector
            :key="kind"
            v-model:selected-ids="organizationIds"
            @selected-nodes="
              (items) =>
                items.forEach((item) => (draftNames[item.id] = item.name + ' · ' + item.code))
            "
            :kind="kind"
            :placeholder="kind === 'INSTITUTION' ? '选择一个或多个机构' : '选择一个或多个部门'"
          />
        </el-form-item>
        <el-form-item v-if="kind === 'INSTANCE'" label="选择用户" required>
          <UserTablePicker v-model="selectedUsers" />
        </el-form-item>
      </div>
      <el-form-item label="适用资源" required>
        <el-checkbox-group v-model="applicableResources">
          <el-checkbox v-for="(label, value) in resources" :key="value" :value="value">{{
            label
          }}</el-checkbox>
        </el-checkbox-group>
      </el-form-item>
      <div class="scope-add-row">
        <el-checkbox v-if="allowChildren" v-model="descendants">包含同类型下级组织</el-checkbox>
        <el-button @click="add">加入范围草稿</el-button>
      </div>
      <el-form-item label="变更原因" style="margin-top: 14px">
        <el-input
          v-model="reason"
          maxlength="200"
          show-word-limit
          placeholder="请填写至少2字原因"
        />
      </el-form-item>
      <div class="scope-submit-row">
        <el-button
          type="primary"
          :disabled="!added.length && !removed.length && !openAdded.length && !openRemoved.length"
          @click="review"
          >预览并保存范围</el-button
        >
      </div>
    </el-form>

    <el-dialog v-model="preview" title="确认范围变更" append-to-body width="min(620px, 94vw)">
      <p class="muted" style="margin-top: 0">
        新增 {{ added.length }} 条，移除 {{ removed.length }} 条。
      </p>
      <p v-for="(label, type) in resources" :key="type">
        {{ label }}：新增 {{ added.filter((rule) => rule.resourceType === type).length }} 条， 移除
        {{ removed.filter((rule) => rule.resourceType === type).length }} 条。
      </p>
      <ul v-if="openAdded.length || openRemoved.length" class="scope-diff-list">
        <li v-for="type in openAdded" :key="type">
          开放全部{{ resources[type] }}。当前已授接口：{{
            snapshot?.grantedEndpoints[type]?.join('、') || '无'
          }}
        </li>
        <li v-for="type in openRemoved" :key="type">
          关闭{{ resources[type] }}开放读取，恢复限定范围或拒绝。
        </li>
      </ul>
      <ul v-if="added.length || removed.length" class="scope-diff-list">
        <li v-for="r in added" :key="key(r)">新增 {{ summary(r) }}</li>
        <li v-for="r in removed" :key="key(r)">移除 {{ summary(r) }}</li>
      </ul>
      <el-form label-position="top" class="scope-preview-form">
        <div class="scope-form-grid">
          <el-form-item label="样例资源类型">
            <el-select v-model="previewType" @change="sample = undefined">
              <el-option
                v-for="(label, value) in resources"
                :key="value"
                :label="label"
                :value="value"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="样例账号（用于本人或所属组织规则）">
            <UserSelector v-model="exampleUser" />
          </el-form-item>
        </div>
        <el-button @click="previewObjects()">预览匹配对象</el-button>
      </el-form>
      <StateBanner :message="sampleError" />
      <template v-if="sample">
        <el-table :data="sample.items" empty-text="当前草稿无匹配对象" style="margin-top: 12px">
          <el-table-column prop="name" label="对象名称" />
        </el-table>
        <el-pagination
          :current-page="samplePage"
          :page-size="10"
          :total="sample.total"
          layout="total, prev, next"
          @current-change="previewObjects"
        />
      </template>
      <template #footer>
        <el-button @click="preview = false">返回修改</el-button>
        <el-button type="primary" @click="save">确认保存</el-button>
      </template>
    </el-dialog>
  </section>
</template>

<style scoped>
.scope-root {
  display: grid;
  gap: 14px;
}
.scope-section {
  background: var(--workbench-surface);
  border: 1px solid var(--border);
  border-radius: var(--workbench-radius);
  padding: 16px;
}
.scope-section h3 {
  margin: 0 0 12px;
  font-size: 14px;
  font-weight: 650;
  color: var(--text);
}
.scope-rule-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--workbench-gap);
  margin-block-end: var(--workbench-gap);
}
.scope-rule-heading h3 {
  margin: 0;
}
.scope-rule-heading .el-select {
  width: 144px;
}
.scope-line {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
}
.scope-names {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--muted);
}
.scope-rule-note {
  display: block;
  margin-block-start: 4px;
  color: var(--muted);
  white-space: normal;
}
.scope-form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 16px;
}
.scope-add-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
  padding-top: 4px;
}
.scope-submit-row {
  display: flex;
  justify-content: flex-end;
}
.scope-diff-list {
  max-height: 24vh;
  overflow: auto;
  margin: 0 0 12px;
  padding-inline-start: 18px;
  font-size: 13px;
  color: var(--text);
}
.scope-preview-form {
  padding-top: 12px;
  border-top: 1px solid var(--weak-border);
}
@media (max-width: 720px) {
  .scope-form-grid {
    grid-template-columns: 1fr;
  }
}
</style>
