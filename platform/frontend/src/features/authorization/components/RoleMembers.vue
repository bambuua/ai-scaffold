<script setup lang="ts">
import { ref, onMounted, nextTick } from 'vue'
import { ElMessage } from 'element-plus'
import StateBanner from '../../../shared/ui/StateBanner.vue'
import { roleMembers, changeMembers, existingMembers } from '../role-api'
import type { Member } from '../role-types'
import { canApi } from '../composables/useAccess'
import { users } from '../../user/api/user'
import type { UserAccount } from '../../user/types/user'
import OrganizationSelector from '../../organization/components/OrganizationSelector.vue'

const candidateTable = ref<import('element-plus').TableInstance>()
const candidateBusy = ref(false),
  existing = ref<string[]>([])
let candidateVersion = 0
const props = defineProps<{
  roleId: string
  protectedRole: boolean
}>()
const rows = ref<Member[]>([]),
  total = ref(0),
  pageNum = ref(1),
  pageSize = ref(20),
  username = ref(''),
  revision = ref(0),
  error = ref(''),
  busy = ref(false),
  adding = ref(false),
  candidates = ref<UserAccount[]>([]),
  candidateKeyword = ref(''),
  candidateInstitution = ref<string | null>(null),
  candidatePage = ref(1),
  candidateTotal = ref(0),
  selected = ref<UserAccount[]>([]),
  reason = ref(''),
  target = ref<Member>()

const statusLabels: Record<string, string> = {
  ACTIVE: '正常',
  DISABLED: '停用',
  CLOSED: '已注销',
}
function statusTagType(status?: string): 'success' | 'warning' | 'info' {
  if (status === 'ACTIVE') return 'success'
  if (status === 'DISABLED') return 'warning'
  return 'info'
}

async function load() {
  busy.value = true
  try {
    const p = await roleMembers(props.roleId, pageNum.value, pageSize.value, username.value)
    rows.value = p.items
    total.value = p.total
    revision.value = p.authRevision
    error.value = ''
  } catch (e) {
    error.value = e instanceof Error ? e.message : '成员读取失败'
  } finally {
    busy.value = false
  }
}
async function loadCandidates() {
  const version = ++candidateVersion
  candidateBusy.value = true
  candidates.value = []
  try {
    const p = await users({
      keyword: candidateKeyword.value,
      institutionId: candidateInstitution.value || undefined,
      status: 'ACTIVE',
      includeSubInstitutions: true,
      pageNum: candidatePage.value,
      pageSize: 20,
    })
    const ids = await existingMembers(
      props.roleId,
      p.items.map((u) => u.id),
    )
    if (version !== candidateVersion) return
    existing.value = ids
    candidates.value = p.items
    candidateTotal.value = p.total
    error.value = ''
  } catch (e) {
    error.value = e instanceof Error ? e.message : '候选读取失败'
  } finally {
    if (version === candidateVersion) candidateBusy.value = false
  }
}
function selectable(row: UserAccount) {
  return (
    !existing.value.includes(row.id) &&
    (selected.value.length < 100 || selected.value.some((u) => u.id === row.id))
  )
}

async function openAdd() {
  target.value = undefined
  selected.value = []
  reason.value = ''
  adding.value = true
  candidatePage.value = 1
  await loadCandidates()
  await nextTick()
  candidateTable.value?.clearSelection()
}
function remove(row: Member) {
  target.value = row
  adding.value = false
  reason.value = ''
}
function confirm() {
  error.value = ''
  if (reason.value.trim().length < 2) {
    error.value = '请填写2—200字的原因'
    return
  }
  if (adding.value && !selected.value.length) {
    error.value = '请选择要新增的用户'
    return
  }
  void save()
}
async function save() {
  busy.value = true
  try {
    await changeMembers(props.roleId, revision.value, {
      addUserIds: adding.value ? selected.value.map((u) => u.id) : [],
      removeUserIds: target.value ? [target.value.userId] : [],
      reason: reason.value.trim(),
    })
    adding.value = false
    target.value = undefined
    await load()
    window.dispatchEvent(new Event('navigation-changed'))
    ElMessage.success('成员关联已更新')
  } catch (e) {
    error.value = e instanceof Error ? e.message : '保存失败；未清空选择，请核对授权版本'
  } finally {
    busy.value = false
  }
}
function selectCandidates(value: UserAccount[]) {
  selected.value = value
}
onMounted(load)
</script>

<template>
  <div v-loading="busy" class="role-members-root">
    <StateBanner :message="error" />
    <div class="member-filter">
      <el-input
        v-model="username"
        placeholder="精确账号定位，不支持模糊匹配"
        clearable
        @keyup.enter="
          () => {
            pageNum = 1
            load()
          }
        "
      />
      <el-button
        @click="
          () => {
            pageNum = 1
            load()
          }
        "
        >查询成员</el-button
      >
      <el-button
        v-if="canApi('POST', '/api/v1/roles/{id}/members') && !protectedRole"
        v-action="'rbac.user.roles'"
        type="primary"
        @click="openAdd"
        >新增成员</el-button
      >
    </div>
    <el-table :data="rows" empty-text="暂无匹配成员">
      <el-table-column label="账号" min-width="150">
        <template #default="{ row }">
          <span v-if="row.profile?.username" class="code-pill">{{ row.profile.username }}</span>
          <span v-else class="muted">资料不可用</span>
        </template>
      </el-table-column>
      <el-table-column label="姓名" min-width="120">
        <template #default="{ row }">{{ row.profile?.displayName || '—' }}</template>
      </el-table-column>
      <el-table-column label="所属机构" min-width="180">
        <template #default="{ row }">{{ row.institutionName || '资料不可用' }}</template>
      </el-table-column>
      <el-table-column label="用户状态" width="110">
        <template #default="{ row }">
          <el-tag :type="statusTagType(row.profile?.status)" effect="plain">
            {{
              row.profile?.status
                ? statusLabels[row.profile.status] || row.profile.status
                : '资料不可用'
            }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column
        v-if="canApi('POST', '/api/v1/roles/{id}/members') && !protectedRole"
        label="操作"
        width="100"
      >
        <template #default="{ row }">
          <el-button v-action="'rbac.user.roles'" link type="danger" @click="remove(row)"
            >撤销成员</el-button
          >
        </template>
      </el-table-column>
    </el-table>
    <el-pagination
      v-model:current-page="pageNum"
      v-model:page-size="pageSize"
      :total="total"
      :page-sizes="[20, 50, 100]"
      layout="total,sizes,prev,pager,next"
      @current-change="load"
      @size-change="
        () => {
          pageNum = 1
          load()
        }
      "
    />
    <el-dialog
      :model-value="adding || !!target"
      append-to-body
      :title="adding ? '新增角色成员' : '撤销角色成员'"
      width="min(850px,96vw)"
      @close="
        () => {
          adding = false
          target = undefined
        }
      "
    >
      <template v-if="adding">
        <el-form
          inline
          class="candidate-filter"
          @submit.prevent="
            () => {
              candidatePage = 1
              loadCandidates()
            }
          "
        >
          <el-form-item label="姓名或账号">
            <el-input v-model="candidateKeyword" placeholder="搜索有效用户" />
          </el-form-item>
          <el-form-item label="机构">
            <OrganizationSelector v-model="candidateInstitution" kind="INSTITUTION" />
          </el-form-item>
          <el-button native-type="submit">查询候选</el-button>
        </el-form>
        <el-table
          ref="candidateTable"
          v-loading="candidateBusy"
          :data="candidates"
          row-key="id"
          @selection-change="selectCandidates"
        >
          <el-table-column
            type="selection"
            :reserve-selection="true"
            :selectable="selectable"
            width="45"
          />
          <el-table-column prop="username" label="账号">
            <template #default="{ row }">
              <span class="code-pill">{{ row.username }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="displayName" label="姓名" />
          <el-table-column prop="institutionName" label="机构" />
          <el-table-column prop="departmentName" label="部门" />
        </el-table>
        <p class="muted" style="margin: 10px 0 6px; font-size: 12.5px">
          已选 {{ selected.length }} / 100 人；已有成员不可重复选择，跨页保留选择。
        </p>
        <el-pagination
          v-model:current-page="candidatePage"
          :total="candidateTotal"
          :page-size="20"
          layout="total,prev,pager,next"
          @current-change="loadCandidates"
        />
      </template>
      <p v-else>
        撤销 <strong>{{ target?.profile?.username || target?.userId }}</strong>
        与此角色的关联；其他角色授予相同动作时仍然有效。
      </p>
      <el-form label-position="top" style="margin-top: 14px">
        <el-form-item label="操作原因" required>
          <el-input
            v-model="reason"
            type="textarea"
            :maxlength="200"
            placeholder="请填写2—200字操作原因"
          />
        </el-form-item>
      </el-form>
      <StateBanner :message="error" />
      <template #footer>
        <el-button
          @click="
            () => {
              adding = false
              target = undefined
            }
          "
          >取消</el-button
        >
        <el-button type="primary" @click="confirm">确认提交成员变更</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.role-members-root {
  display: grid;
  gap: 12px;
}
.member-filter {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}
.member-filter .el-input {
  max-width: 280px;
}
.candidate-filter {
  margin-bottom: 12px;
}
</style>
