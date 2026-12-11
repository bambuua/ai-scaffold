<script setup lang="ts">
import PageTitleBar from '../../../shared/ui/PageTitleBar.vue'
import { computed, onMounted, ref, watch } from 'vue'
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
    <PageTitleBar title="数据字典" />
    <div class="dictionary-layout">
      <aside class="dictionary-panel" aria-label="字典类型">
        <div class="dictionary-type-toolbar">
          <h2>字典类型</h2>
          <div class="heading-actions" role="group" aria-label="字典类型操作">
            <el-button
              v-if="canApi('POST', '/api/v1/dictionary-types')"
              type="primary"
              @click="openType()"
              >新增类型</el-button
            >
            <el-button
              v-if="currentType?.version && canApi('PATCH', '/api/v1/dictionary-types/{code}')"
              @click="openType(currentType)"
              >编辑类型</el-button
            >
          </div>
        </div>
        <el-alert v-if="kindError" :title="kindError" type="error" :closable="false" />
        <el-button v-if="kindError" @click="loadKinds()">重新加载字典类型</el-button>
        <ul>
          <li v-for="type in kinds" :key="type.code">
            <button type="button" :aria-pressed="type.code === kind" @click="kind = type.code">
              {{ type.name }} <small>{{ type.code }}</small>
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
        <el-alert v-if="error" :title="error" type="error" :closable="false" />
        <el-button v-if="error" @click="load">重试</el-button>
        <el-table max-height="var(--ui-list-max-height)" :data="result.records" row-key="code">
          <el-table-column prop="code" label="编码" />
          <el-table-column prop="label" label="标签" />
          <el-table-column prop="sortOrder" label="排序" />
          <el-table-column label="引用数">
            <template #default="{ row }">{{ row.referenceCount ?? '未接入统计' }}</template>
          </el-table-column>
          <el-table-column label="状态">
            <template #default="{ row }">
              <el-tag :type="row.enabled ? 'success' : 'info'" effect="plain">
                {{ row.enabled ? '启用' : '停用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作">
            <template #default="{ row }"
              ><el-button
                v-if="canApi('PATCH', '/api/v1/dictionaries/{type}/items/{code}')"
                link
                type="primary"
                @click="open(row)"
                >编辑</el-button
              ></template
            >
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
      <el-alert v-if="saveError" :title="saveError" type="error" :closable="false" />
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
        <el-form-item label="标签" required
          ><el-input v-model="editing.label" maxlength="80"
        /></el-form-item>
        <el-form-item label="排序"
          ><el-input-number v-model="editing.sortOrder" :min="0"
        /></el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="editing.enabled" aria-label="启用字典条目" />
          <p v-if="!editing.enabled">
            <template v-if="editing.referenceCount != null"
              >当前引用 {{ editing.referenceCount }} 条。</template
            >
            停用后保留已有记录，新增或改绑时不可选择。
          </p>
        </el-form-item>
        <el-form-item label="变更原因" required
          ><el-input v-model="reason" maxlength="200"
        /></el-form-item>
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
      <el-alert v-if="typeError" :title="typeError" type="error" :closable="false" />
      <el-form v-if="typeForm" label-position="top" @submit.prevent="saveType">
        <el-form-item label="类型名称" required
          ><el-input v-model="typeForm.name" maxlength="64"
        /></el-form-item>
        <el-form-item label="类型编码" required>
          <el-input
            v-model="typeForm.code"
            :readonly="!!typeForm.version"
            maxlength="32"
            placeholder="大写字母开头，可含数字和下划线"
          />
        </el-form-item>
        <el-form-item label="排序" required
          ><el-input-number v-model="typeForm.sortOrder" :min="0" :precision="0"
        /></el-form-item>
        <el-form-item label="用途说明"
          ><el-input v-model="typeForm.description" type="textarea" maxlength="200"
        /></el-form-item>
        <el-button
          type="primary"
          native-type="submit"
          :loading="typeSaving"
          :disabled="!typeForm.name.trim() || !typeForm.code.trim()"
          >保存</el-button
        >
      </el-form>
    </el-dialog>
  </section>
</template>

<style scoped>
.dictionary-panel {
  min-width: 0;
  padding: 16px;
  border: 1px solid var(--border);
  border-radius: 9px;
  background: var(--workbench-surface, white);
}
.dictionary-toolbar {
  display: flex;
  align-items: start;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}
.dictionary-type-toolbar {
  display: grid;
  gap: var(--workbench-gap);
}
.dictionary-panel h2 {
  margin: 0;
}
.dictionary-toolbar p {
  margin: 4px 0 0;
  color: var(--muted);
}
.dictionary-layout {
  display: grid;
  grid-template-columns: 224px minmax(0, 1fr);
  gap: 24px;
}
aside ul {
  list-style: none;
  padding: 0;
  margin-block: var(--workbench-section-gap) 0;
}
aside li button {
  display: block;
  text-align: left;
  width: 100%;
  padding: 10px;
  cursor: pointer;
  background: var(--el-bg-color);
  color: var(--el-text-color-primary);
  border: 1px solid var(--el-border-color);
}
aside li button[aria-pressed='true'] {
  background: var(--el-color-primary-light-9);
  border-color: var(--el-color-primary);
}
aside small {
  display: block;
  color: var(--muted);
  font-size: var(--ui-caption-size);
}
@media (max-width: 760px) {
  .dictionary-layout {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
