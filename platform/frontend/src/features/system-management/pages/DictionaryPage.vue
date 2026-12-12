<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import DeleteConfirmation from '../components/DeleteConfirmation.vue'
import PageTitleBar from '../../../shared/ui/PageTitleBar.vue'
import StateBanner from '../../../shared/ui/StateBanner.vue'
import { ApiFailure, request, write } from '../../../shared/http/client'
import { canApi } from '../../authorization/composables/useAccess'

interface Item {
  code: string
  label: string
  enabled: boolean
  sortOrder: number
  version: number
  referenceCount?: number | null
}
interface Page {
  records: Item[]
  total: number
}

interface DictionaryType {
  code: string
  name: string
  description: string
  sortOrder: number
  version: number
}
const names: Record<string, string> = { INSTITUTION: '机构类型', DEPARTMENT: '部门类型' }
const kinds = ref<DictionaryType[]>([])
const kind = ref('')
const currentType = computed(() => kinds.value.find((type) => type.code === kind.value))
const heading = computed(() => currentType.value?.name || kind.value)
const typeForm = ref<DictionaryType>()
const typeSaving = ref(false)
const typeError = ref('')
const kindError = ref('')
const page = ref(1)
const result = ref<Page>({ records: [], total: 0 })
const error = ref('')
const editing = ref<Item>()
const dialogKind = ref('')
const reason = ref('')
const saveError = ref('')
const saving = ref(false)
const size = 20
const path = (type: string) => '/api/v1/dictionaries/' + type + '/items'
let sequence = 0

async function loadKinds(preferred = kind.value || 'INSTITUTION') {
  kindError.value = ''
  try {
    try {
      kinds.value = await request<DictionaryType[]>('/api/v1/dictionary-types/catalog')
    } catch (err) {
      if (!(err instanceof ApiFailure) || err.status !== 403) throw err
      // 兼容仅持有原类型查询权限的角色。
      const codes = await request<string[]>('/api/v1/dictionary-types')
      kinds.value = codes.map((code) => ({
        code,
        name: names[code] || code,
        description: '',
        sortOrder: 0,
        version: 0,
      }))
    }
    kind.value = kinds.value.some((type) => type.code === preferred)
      ? preferred
      : kinds.value[0]?.code || ''
  } catch (err) {
    kindError.value = (err as Error).message
  }
}

const deletion = ref<{ type: DictionaryType; item?: Item }>()
/** 删除时使用打开确认框时的类型和版本，不能误用切换后的选中项。 */
async function deleteDictionary(reason: string) {
  if (!deletion.value) throw new Error('请重新选择删除对象')
  const { type, item } = deletion.value
  const url = item
    ? path(type.code) + '/' + encodeURIComponent(item.code)
    : '/api/v1/dictionary-types/' + encodeURIComponent(type.code)
  await write(url, { reason }, 'DELETE', {
    'If-Match': '"' + (item?.version ?? type.version) + '"',
  })
  if (!item) await loadKinds()
  else if (result.value.records.length === 1 && page.value > 1) page.value--
  else await load()
}

function openType(type?: DictionaryType) {
  typeError.value = ''
  typeForm.value = type
    ? { ...type }
    : { code: '', name: '', description: '', sortOrder: 0, version: 0 }
}

async function saveType() {
  const type = typeForm.value
  if (!type || typeSaving.value) return
  typeError.value = ''
  typeSaving.value = true
  try {
    const root = '/api/v1/dictionary-types'
    const saved = await write<DictionaryType>(
      type.version ? root + '/' + encodeURIComponent(type.code) : root,
      {
        code: type.code,
        name: type.name,
        description: type.description,
        sortOrder: type.sortOrder,
      },
      type.version ? 'PATCH' : 'POST',
      type.version ? { 'If-Match': '"' + type.version + '"' } : undefined,
    )
    typeForm.value = undefined
    await loadKinds(saved.code)
  } catch (err) {
    typeError.value = (err as Error).message
  } finally {
    typeSaving.value = false
  }
}

async function load() {
  const current = ++sequence
  const type = kind.value
  if (!type) return
  const number = page.value
  error.value = ''
  try {
    const data = await request<Page>(path(type) + '?pageNum=' + number + '&pageSize=' + size)
    if (current === sequence) result.value = data
  } catch (err) {
    if (current === sequence) error.value = (err as Error).message
  }
}

function open(row?: Item) {
  dialogKind.value = kind.value
  editing.value = row
    ? { ...row }
    : { code: '', label: '', enabled: true, sortOrder: 0, version: 0 }
  reason.value = ''
  saveError.value = ''
}

async function save() {
  const item = editing.value
  if (!item || saving.value) return
  saving.value = true
  saveError.value = ''
  try {
    const url = path(dialogKind.value)
    await write(
      item.version ? url + '/' + encodeURIComponent(item.code) : url,
      {
        code: item.code,
        label: item.label,
        enabled: item.enabled,
        sortOrder: item.sortOrder,
        reason: reason.value,
      },
      item.version ? 'PATCH' : 'POST',
      item.version ? { 'If-Match': '"' + item.version + '"' } : undefined,
    )
    editing.value = undefined
    await load()
  } catch (err) {
    saveError.value = (err as Error).message
  } finally {
    saving.value = false
  }
}

watch(
  kind,
  () => {
    result.value = { records: [], total: 0 }
    page.value = 1
  },
  { flush: 'sync' },
)
watch([kind, page], load)
onMounted(() => loadKinds())
</script>

<template>
  <section class="page-content">
    <PageTitleBar
      title="数据字典"
      subtitle="统一维护平台标准编码类型与枚举条目，停用条目自动保留历史业务引用"
    />
    <div class="dictionary-layout">
      <aside class="dictionary-panel" aria-label="字典类型">
        <div class="dictionary-type-toolbar">
          <div class="dictionary-type-head">
            <h2>字典类型</h2>
            <span class="code-pill">{{ kinds.length }}</span>
          </div>
          <div class="heading-actions" role="group" aria-label="字典类型操作">
            <el-button
              v-if="canApi('POST', '/api/v1/dictionary-types')"
              type="primary"
              size="small"
              @click="openType()"
              >新增类型</el-button
            >
            <el-button
              v-if="currentType?.version && canApi('PATCH', '/api/v1/dictionary-types/{code}')"
              size="small"
              @click="openType(currentType)"
              >编辑类型</el-button
            >
            <el-button
              v-if="
                currentType?.version &&
                !(kind in names) &&
                canApi('DELETE', '/api/v1/dictionary-types/{code}')
              "
              size="small"
              type="danger"
              plain
              @click="deletion = { type: currentType }"
              >删除类型</el-button
            >
          </div>
        </div>
        <StateBanner
          :message="kindError"
          show-retry
          retry-label="重新加载字典类型"
          @retry="loadKinds()"
        />
        <ul class="dictionary-type-list">
          <li v-for="type in kinds" :key="type.code">
            <button type="button" :aria-pressed="type.code === kind" @click="kind = type.code">
              <span class="dict-type-name">{{ type.name }}</span>
              <small class="dict-type-code">{{ type.code }}</small>
            </button>
          </li>
        </ul>
      </aside>
      <section v-if="kind" class="dictionary-panel">
        <div class="dictionary-toolbar">
          <div>
            <h2>{{ heading }}字典项</h2>
            <p v-if="currentType?.description">{{ currentType.description }}</p>
          </div>
          <div class="heading-actions" role="group" aria-label="字典项操作">
            <el-button
              v-if="canApi('POST', '/api/v1/dictionaries/{type}/items')"
              type="primary"
              @click="open()"
              >新增条目</el-button
            >
          </div>
        </div>
        <StateBanner :message="error" show-retry @retry="load" />
        <el-table max-height="var(--ui-list-max-height)" :data="result.records" row-key="code">
          <el-table-column prop="code" label="编码" min-width="150">
            <template #default="{ row }">
              <span class="code-pill">{{ row.code }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="label" label="标签" min-width="150" />
          <el-table-column prop="sortOrder" label="排序" width="90" align="right">
            <template #default="{ row }">
              <span class="tabular-num">{{ row.sortOrder }}</span>
            </template>
          </el-table-column>
          <el-table-column label="引用数" width="120" align="right">
            <template #default="{ row }">
              <span class="tabular-num">{{ row.referenceCount ?? '未接入统计' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag :type="row.enabled ? 'success' : 'info'" effect="plain">
                {{ row.enabled ? '启用' : '停用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="136">
            <template #default="{ row }">
              <el-button
                v-if="canApi('PATCH', '/api/v1/dictionaries/{type}/items/{code}')"
                link
                type="primary"
                @click="open(row)"
                >编辑</el-button
              >
              <el-tooltip
                v-if="currentType && canApi('DELETE', '/api/v1/dictionaries/{type}/items/{code}')"
                :disabled="!row.referenceCount"
                content="请先解除业务引用，也可以停用条目"
              >
                <span
                  ><el-button
                    link
                    type="danger"
                    :disabled="!!row.referenceCount"
                    @click="deletion = { type: currentType, item: row }"
                    >删除</el-button
                  ></span
                >
              </el-tooltip>
            </template>
          </el-table-column>
        </el-table>
        <el-pagination
          v-model:current-page="page"
          :page-size="size"
          :total="result.total"
          layout="total, prev, pager, next"
        />
      </section>
    </div>
    <el-dialog
      :model-value="!!editing"
      :title="editing?.version ? '编辑条目' : '新增条目'"
      width="min(520px, 92vw)"
      @update:model-value="
        (show: boolean) => {
          if (!show) editing = undefined
        }
      "
    >
      <StateBanner :message="saveError" />
      <el-form v-if="editing" label-position="top" @submit.prevent="save">
        <el-form-item label="字典类型">{{
          kinds.find((type) => type.code === dialogKind)?.name || dialogKind
        }}</el-form-item>
        <el-form-item label="编码" required>
          <el-input
            v-model="editing.code"
            :readonly="!!editing.version"
            placeholder="大写字母开头，可含数字和下划线"
            maxlength="64"
          />
        </el-form-item>
        <el-form-item label="标签" required>
          <el-input v-model="editing.label" maxlength="80" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="editing.sortOrder" :min="0" />
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="editing.enabled" aria-label="启用字典条目" />
          <p v-if="!editing.enabled" class="muted" style="margin: 6px 0 0; font-size: 12px">
            <template v-if="editing.referenceCount != null"
              >当前引用 {{ editing.referenceCount }} 条。</template
            >
            停用后保留已有记录，新增或改绑时不可选择。
          </p>
        </el-form-item>
        <el-form-item label="变更原因" required>
          <el-input v-model="reason" maxlength="200" />
        </el-form-item>
        <el-button
          type="primary"
          native-type="submit"
          :loading="saving"
          :disabled="!editing.code.trim() || !editing.label.trim() || !reason.trim()"
          >保存</el-button
        >
      </el-form>
    </el-dialog>
    <el-dialog
      :model-value="!!typeForm"
      :title="typeForm?.version ? '编辑字典类型' : '新增字典类型'"
      width="min(520px, 92vw)"
      @close="typeForm = undefined"
    >
      <StateBanner :message="typeError" />
      <el-form v-if="typeForm" label-position="top" @submit.prevent="saveType">
        <el-form-item label="类型名称" required>
          <el-input v-model="typeForm.name" maxlength="64" />
        </el-form-item>
        <el-form-item label="类型编码" required>
          <el-input
            v-model="typeForm.code"
            :readonly="!!typeForm.version"
            maxlength="32"
            placeholder="大写字母开头，可含数字和下划线"
          />
        </el-form-item>
        <el-form-item label="排序" required>
          <el-input-number v-model="typeForm.sortOrder" :min="0" :precision="0" />
        </el-form-item>
        <el-form-item label="用途说明">
          <el-input v-model="typeForm.description" type="textarea" maxlength="200" />
        </el-form-item>
        <el-button
          type="primary"
          native-type="submit"
          :loading="typeSaving"
          :disabled="!typeForm.name.trim() || !typeForm.code.trim()"
          >保存</el-button
        >
      </el-form>
    </el-dialog>
    <DeleteConfirmation
      v-if="deletion"
      :title="deletion.item ? '删除条目' : '删除类型'"
      :name="
        deletion.item
          ? deletion.item.label + ' · ' + deletion.item.code
          : deletion.type.name + ' · ' + deletion.type.code
      "
      :impact="
        deletion.item
          ? '删除后条目将不再可选，原编码不能复用。如需保留历史使用方式，可改为停用。'
          : '仅可删除没有条目的自定义类型。删除后原编码不能复用。'
      "
      :remove="deleteDictionary"
      @close="deletion = undefined"
    />
  </section>
</template>

<style scoped>
.dictionary-panel {
  min-width: 0;
  padding: var(--workbench-panel-padding);
  border: 1px solid var(--border);
  border-radius: var(--workbench-radius);
  background: var(--workbench-surface);
  box-shadow: var(--shadow-xs);
}
.dictionary-toolbar {
  display: flex;
  align-items: start;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  margin-block-end: 14px;
}
.dictionary-type-toolbar .heading-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.dictionary-type-toolbar .el-button + .el-button {
  margin-left: 0;
}
.dictionary-type-toolbar {
  display: grid;
  gap: 10px;
}
.dictionary-type-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
.dictionary-panel h2 {
  margin: 0;
  font-size: var(--ui-section-title-size);
  font-weight: var(--ui-title-weight);
  color: var(--text);
}
.dictionary-toolbar p {
  margin: 4px 0 0;
  font-size: 13px;
  color: var(--muted);
}
.dictionary-layout {
  display: grid;
  grid-template-columns: 248px minmax(0, 1fr);
  gap: 16px;
}
.dictionary-type-list {
  list-style: none;
  padding: 0;
  margin: 14px 0 0;
  display: grid;
  gap: 6px;
}
.dictionary-type-list li button {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 2px;
  text-align: left;
  width: 100%;
  padding: 9px 12px;
  cursor: pointer;
  background: var(--workbench-surface);
  color: var(--text);
  border: 1px solid var(--border);
  border-radius: var(--ui-control-radius);
  transition:
    border-color 0.15s ease,
    background-color 0.15s ease;
}
.dictionary-type-list li button:hover {
  border-color: color-mix(in srgb, var(--primary) 40%, var(--border));
  background: var(--workbench-subtle);
}
.dictionary-type-list li button[aria-pressed='true'] {
  background: var(--workbench-selected);
  border-color: color-mix(in srgb, var(--primary) 45%, var(--border));
  box-shadow: inset 3px 0 0 var(--primary);
}
.dict-type-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--text);
}
.dict-type-code {
  display: block;
  color: var(--muted);
  font-family: var(--ui-mono-family);
  font-size: 11px;
}
.tabular-num {
  font-variant-numeric: tabular-nums;
}
@media (max-width: 760px) {
  .dictionary-layout {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
