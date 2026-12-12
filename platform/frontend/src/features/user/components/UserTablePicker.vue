<script setup lang="ts">
import { computed, ref } from 'vue'
import OrganizationSelector from '../../organization/components/OrganizationSelector.vue'
import { users } from '../api/user'
import type { UserAccount } from '../types/user'

const props = defineProps<{ single?: boolean; title?: string; disabled?: boolean }>()
const selected = defineModel<UserAccount[]>({ required: true })
const open = ref(false)
const draft = ref(new Map<string, UserAccount>())
const rows = ref<UserAccount[]>([])
const input = ref('')
const institutionId = ref<string | null>(null)
const departmentId = ref<string | null>(null)
const keyword = ref('')
const pageNum = ref(1)
const total = ref(0)
const loading = ref(false)
const error = ref('')
const pageSize = 15
const chosen = computed(() => [...draft.value.values()])
let requestId = 0

/** 每次只查服务端一页，筛选和翻页不清除已经勾选的用户。 */
async function load(page = 1) {
  const id = ++requestId
  loading.value = true
  error.value = ''
  rows.value = []
  try {
    const result = await users({
      status: 'ACTIVE',
      keyword: keyword.value,
      institutionId: institutionId.value,
      departmentId: departmentId.value,
      includeSubInstitutions: false,
      pageNum: page,
      pageSize,
    })
    if (id !== requestId) return
    rows.value = result.items
    pageNum.value = result.pageNum
    total.value = result.total
  } catch (e) {
    if (id === requestId) error.value = e instanceof Error ? e.message : '用户候选查询失败'
  } finally {
    if (id === requestId) loading.value = false
  }
}

function show() {
  draft.value = new Map(selected.value.map((account) => [account.id, account]))
  input.value = ''
  institutionId.value = null
  departmentId.value = null
  keyword.value = ''
  total.value = 0
  pageNum.value = 1
  open.value = true
  void load()
}

function search() {
  keyword.value = input.value.trim()
  void load()
}

/** 部门候选只使用当前机构，换机构前清空旧部门并从第一页重新查询。 */
function changeInstitution(id: string | null) {
  institutionId.value = id
  departmentId.value = null
  void load()
}

function changeDepartment(id: string | null) {
  departmentId.value = id
  void load()
}

function resetFilters() {
  input.value = ''
  keyword.value = ''
  changeInstitution(null)
}

function toggle(account: UserAccount, checked: boolean) {
  if (props.single && checked) draft.value.clear()
  if (checked) draft.value.set(account.id, account)
  else draft.value.delete(account.id)
}

function confirm() {
  if (props.single && chosen.value.length !== 1) return
  selected.value = chosen.value
  open.value = false
}
</script>

<template>
  <div class="user-picker">
    <el-button :disabled="disabled" @click="show">{{ title || '选择用户' }}</el-button>
    <span
      v-if="single && selected[0]"
      class="user-picker-name"
      :title="selected[0].displayName + ' · ' + selected[0].username"
      >{{ selected[0].displayName }} · {{ selected[0].username }}</span
    >
    <span v-else-if="selected.length">已选 {{ selected.length }} 位用户</span>
    <el-button v-if="selected.length" link :disabled="disabled" @click="selected = []">{{
      single ? '清空负责人' : '清空已选'
    }}</el-button>
    <el-dialog v-model="open" :title="title || '选择用户'" append-to-body width="min(860px, 94vw)">
      <form class="user-picker-toolbar" @submit.prevent.stop="search">
        <el-input v-model="input" clearable aria-label="搜索用户" placeholder="搜索账号或姓名" />
        <div class="user-picker-filter" role="group" aria-label="机构筛选">
          <OrganizationSelector
            :model-value="institutionId"
            kind="INSTITUTION"
            placeholder="全部机构"
            @update:model-value="changeInstitution"
          />
        </div>
        <div class="user-picker-filter" role="group" aria-label="部门筛选">
          <OrganizationSelector
            :model-value="departmentId"
            kind="DEPARTMENT"
            :institution-id="institutionId ?? undefined"
            :disabled="!institutionId"
            :placeholder="institutionId ? '全部部门' : '先选择机构'"
            @update:model-value="changeDepartment"
          />
        </div>
        <el-button native-type="submit" type="primary">搜索</el-button>
        <el-button @click="resetFilters">重置筛选</el-button>
      </form>
      <el-alert v-if="error" :title="error" type="error" :closable="false" />
      <el-table
        v-loading="loading"
        :data="rows"
        row-key="id"
        max-height="360"
        :empty-text="
          keyword || institutionId || departmentId ? '没有匹配的启用用户' : '暂无可选择的启用用户'
        "
      >
        <el-table-column label="选择" width="76">
          <template #default="{ row }">
            <el-radio
              v-if="single"
              :model-value="chosen[0]?.id"
              :value="row.id"
              :aria-label="'选择负责人 ' + row.username"
              @change="toggle(row, true)"
              ><span
            /></el-radio>
            <el-checkbox
              v-else
              :model-value="draft.has(row.id)"
              :aria-label="'选择用户 ' + row.username"
              @update:model-value="toggle(row, $event === true)"
            />
          </template>
        </el-table-column>
        <el-table-column label="账号" prop="username" min-width="145" show-overflow-tooltip />
        <el-table-column label="姓名" prop="displayName" min-width="110" show-overflow-tooltip />
        <el-table-column
          label="所属机构"
          prop="institutionName"
          min-width="145"
          show-overflow-tooltip
        />
        <el-table-column label="所属部门" min-width="130" show-overflow-tooltip>
          <template #default="{ row }">{{ row.departmentName || '机构直属' }}</template>
        </el-table-column>
      </el-table>
      <el-pagination
        v-if="total"
        class="user-picker-pagination"
        layout="total, prev, pager, next"
        :current-page="pageNum"
        :page-size="pageSize"
        :total="total"
        :disabled="loading"
        @current-change="load"
      />
      <section v-if="chosen.length" aria-label="已选用户">
        <div class="user-picker-toolbar">
          <strong>已选 {{ chosen.length }} 位用户</strong>
          <el-button link @click="draft.clear()">清空已选</el-button>
        </div>
        <div class="user-picker-tags">
          <el-tag
            v-for="account in chosen"
            :key="account.id"
            closable
            @close="toggle(account, false)"
          >
            {{ account.displayName }} · {{ account.username }}
          </el-tag>
        </div>
      </section>
      <template #footer>
        <el-button @click="open = false">取消</el-button>
        <el-button
          type="primary"
          :disabled="single && (chosen.length !== 1 || loading)"
          @click="confirm"
          >确认选择</el-button
        >
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.user-picker {
  max-width: 100%;
  min-width: 0;
}
.user-picker-name {
  min-width: 0;
  flex: 1;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.user-picker,
.user-picker-toolbar,
.user-picker-tags {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--workbench-gap);
}
.user-picker-toolbar,
.user-picker-pagination {
  margin-block: 0 var(--workbench-section-gap);
}
.user-picker-pagination {
  margin-block-start: var(--workbench-section-gap);
}
.user-picker-toolbar > .el-input,
.user-picker-filter {
  flex: 1 1 160px;
  min-width: 0;
}
.user-picker-tags {
  max-height: 112px;
  overflow: auto;
}
</style>
