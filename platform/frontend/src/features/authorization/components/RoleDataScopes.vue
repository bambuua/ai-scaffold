<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { request, write } from '../../../shared/http/client'
import OrganizationSelector from '../../organization/components/OrganizationSelector.vue'
import UserSelector from '../../user/components/UserSelector.vue'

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
  rules: Rule[]
  authRevision: number
  anchorNames: Record<string, string>
  grantedEndpoints: Partial<Record<Resource, string[]>>
  openTypes: Resource[]
  resourceTypes: Record<Resource, string>
}

const props = defineProps<{ roleId: string; editable: boolean }>()
const endpoint = `/api/v1/roles/${props.roleId}/data-scopes`
const snapshot = ref<Snapshot>()
const rules = ref<Rule[]>([])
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
const target = ref<string | null>(null)
const departmentInstitution = ref<string | null>(null)
const resource = ref<Resource>('INSTITUTION')
const kind = ref<Kind>('OWN_INSTITUTION')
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
const choices = computed<Kind[]>(() => {
  if (resource.value === 'INSTITUTION') return ['OWN_INSTITUTION', 'INSTITUTION']
  if (resource.value === 'DEPARTMENT')
    return ['OWN_INSTITUTION', 'INSTITUTION', 'OWN_DEPARTMENT', 'DEPARTMENT']
  return ['SELF', 'OWN_INSTITUTION', 'INSTITUTION', 'OWN_DEPARTMENT', 'DEPARTMENT', 'INSTANCE']
})
const explicit = computed(() => ['INSTITUTION', 'DEPARTMENT', 'INSTANCE'].includes(kind.value))
const allowChildren = computed(() => !['SELF', 'INSTANCE'].includes(kind.value))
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
const modes = computed(() =>
  (Object.keys(resources.value) as Resource[]).map((type) => ({
    type,
    name: resources.value[type],
    mode: openTypes.value.includes(type)
      ? '开放读取'
      : rules.value.some((rule) => rule.resourceType === type)
        ? '限定范围'
        : '未授权',
  })),
)
function resetTarget() {
  target.value = null
  departmentInstitution.value = null
  descendants.value = false
}
function changeResource() {
  kind.value = choices.value[0]!
  resetTarget()
}
function add() {
  const rule = {
    resourceType: resource.value,
    scopeKind: kind.value,
    anchorId: target.value || '',
    includeDescendants: allowChildren.value && descendants.value,
  }
  if (explicit.value && !target.value) {
    error.value = '请选择范围对象'
    return
  }
  if (rules.value.some((r) => key(r) === key(rule))) {
    error.value = '这条范围规则已存在'
    return
  }
  error.value = ''
  rules.value = [...rules.value, rule]
  resetTarget()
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
  previewType.value = resource.value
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
  `${resources.value[rule.resourceType]} · ${kinds[rule.scopeKind]}${rule.anchorId ? ' · ' + (snapshot.value?.anchorNames[rule.anchorId] || rule.anchorId) : ''}${rule.includeDescendants ? ' · 包含下级' : ''}`
onMounted(load)
</script>

<template>
  <section v-loading="busy">
    <p>为已授接口限定可读取的机构、部门或用户。所属组织和下级范围随当前组织结构变化。</p>
    <el-table :data="modes" aria-label="各资源访问方式">
      <el-table-column prop="name" label="资源类型" />
      <el-table-column prop="mode" label="访问方式" />
      <el-table-column v-if="editable && snapshot" label="开放读取">
        <template #default="{ row }">
          <el-checkbox-group v-model="openTypes">
            <el-checkbox :value="row.type" :aria-label="row.name + '开放读取'"
              >开放读取</el-checkbox
            >
          </el-checkbox-group>
        </template>
      </el-table-column>
    </el-table>
    <p>
      开放后，同一角色已授予的读取接口可访问该类型全部数据。关闭后恢复原限定规则；无规则时拒绝访问。
    </p>
    <p v-if="snapshot">
      {{ resources[resource] }}已授接口：{{
        snapshot.grantedEndpoints[resource]?.join('、') || '无，单独保存范围不会开放接口'
      }}
    </p>
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <el-table :data="rules" empty-text="未配置任何数据范围">
      <el-table-column label="资源与范围" min-width="350">
        <template #default="{ row }"
          >{{ summary(row)
          }}{{ openTypes.includes(row.resourceType) ? ' · 开放期间暂停' : '' }}</template
        >
      </el-table-column>
      <el-table-column v-if="editable" label="操作" width="90">
        <template #default="{ $index }"
          ><el-button link type="danger" @click="rules.splice($index, 1)">移除</el-button></template
        >
      </el-table-column>
    </el-table>
    <el-form v-if="editable && snapshot" label-position="top" @submit.prevent>
      <el-form-item label="资源类型"
        ><el-select v-model="resource" @change="changeResource">
          <el-option
            v-for="(label, value) in resources"
            :key="value"
            :label="label"
            :value="value"
          /> </el-select
      ></el-form-item>
      <el-form-item label="范围来源"
        ><el-select v-model="kind" @change="resetTarget">
          <el-option
            v-for="value in choices"
            :key="value"
            :label="kinds[value]"
            :value="value"
          /> </el-select
      ></el-form-item>
      <el-form-item
        v-if="kind === 'INSTITUTION' || kind === 'DEPARTMENT'"
        label="选择机构"
        required
      >
        <OrganizationSelector v-if="kind === 'INSTITUTION'" v-model="target" kind="INSTITUTION" />
        <OrganizationSelector
          v-else
          v-model="departmentInstitution"
          kind="INSTITUTION"
          @update:model-value="target = null"
        />
      </el-form-item>
      <el-form-item v-if="kind === 'DEPARTMENT'" label="选择部门" required>
        <OrganizationSelector
          v-model="target"
          kind="DEPARTMENT"
          :institution-id="departmentInstitution || undefined"
          :disabled="!departmentInstitution"
        />
      </el-form-item>
      <el-form-item v-if="kind === 'INSTANCE'" label="选择用户" required
        ><UserSelector v-model="target"
      /></el-form-item>
      <el-checkbox v-if="allowChildren" v-model="descendants">包含同类型下级组织</el-checkbox>
      <div><el-button @click="add">加入范围草稿</el-button></div>
      <el-form-item label="变更原因"
        ><el-input v-model="reason" maxlength="200" show-word-limit
      /></el-form-item>
      <el-button
        type="primary"
        :disabled="!added.length && !removed.length && !openAdded.length && !openRemoved.length"
        @click="review"
        >预览并保存范围</el-button
      >
    </el-form>
    <el-dialog v-model="preview" title="确认范围变更" append-to-body>
      <p>新增 {{ added.length }} 条，移除 {{ removed.length }} 条。</p>
      <ul v-if="openAdded.length || openRemoved.length">
        <li v-for="type in openAdded" :key="type">
          开放全部{{ resources[type] }}。当前已授接口：{{
            snapshot?.grantedEndpoints[type]?.join('、') || '无'
          }}
        </li>
        <li v-for="type in openRemoved" :key="type">
          关闭{{ resources[type] }}开放读取，恢复限定范围或拒绝。
        </li>
      </ul>
      <ul>
        <li v-for="r in added" :key="key(r)">新增 {{ summary(r) }}</li>
        <li v-for="r in removed" :key="key(r)">移除 {{ summary(r) }}</li>
      </ul>
      <el-form label-position="top">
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
        <el-button @click="previewObjects()">预览匹配对象</el-button>
      </el-form>
      <el-alert v-if="sampleError" :title="sampleError" type="error" :closable="false" />
      <template v-if="sample">
        <el-table :data="sample.items" empty-text="当前草稿无匹配对象"
          ><el-table-column prop="name" label="对象名称"
        /></el-table>
        <el-pagination
          :current-page="samplePage"
          :page-size="10"
          :total="sample.total"
          layout="total, prev, next"
          @current-change="previewObjects"
        />
      </template>
      <template #footer
        ><el-button @click="preview = false">返回修改</el-button
        ><el-button type="primary" @click="save">确认保存</el-button></template
      >
    </el-dialog>
  </section>
</template>
