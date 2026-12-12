<script setup lang="ts">
import { onMounted, ref } from 'vue'
import StateBanner from '../../../shared/ui/StateBanner.vue'
import { displayTime } from '../../../shared/time'
import { user, userHistory, userAudits } from '../api/user'
import UserRolesPanel from '../../authorization/components/UserRolesPanel.vue'
import { can } from '../../authorization/composables/useAccess'
import UserCredentialCard from '../../security/components/UserCredentialCard.vue'
import { statusLabels } from '../types/user'
import type { UserAccount } from '../types/user'
import type { AuditEntry } from '../../organization/types/organization'

const actionLabels: Record<string, string> = {
  created: '新建用户',
  'profile-updated': '编辑资料',
  'organization-changed': '调整组织',
  disabled: '停用用户',
  enabled: '启用用户',
  closed: '注销用户',
}
const props = defineProps<{ id: string }>()
const emit = defineEmits<{ close: [] }>()
const item = ref<UserAccount>(),
  history = ref<Record<string, unknown>[]>([]),
  audits = ref<AuditEntry[]>([]),
  error = ref(''),
  busy = ref(false),
  pageNum = ref(1),
  total = ref(0)

function statusTagType(status: UserAccount['status']): 'success' | 'warning' | 'info' {
  if (status === 'ACTIVE') return 'success'
  if (status === 'DISABLED') return 'warning'
  return 'info'
}

async function loadHistory() {
  const page = await userHistory(props.id, pageNum.value)
  history.value = page.items
  total.value = page.total
}
async function load() {
  busy.value = true
  error.value = ''
  try {
    item.value = await user(props.id)
    await Promise.all([
      loadHistory(),
      userAudits(props.id).then((value) => {
        audits.value = value
      }),
    ])
  } catch (e) {
    error.value = e instanceof Error ? e.message : '详情加载失败'
  } finally {
    busy.value = false
  }
}
async function changePage() {
  try {
    await loadHistory()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '历史加载失败'
  }
}
onMounted(load)
</script>

<template>
  <el-drawer :model-value="true" title="用户详情" size="min(720px, 100vw)" @close="emit('close')">
    <StateBanner :message="error" show-retry @retry="load" />
    <div v-if="item" v-loading="busy" class="user-detail-body">
      <div class="user-detail-hero">
        <span class="entity-avatar">{{ (item.displayName || item.username).slice(0, 1) }}</span>
        <div class="user-detail-meta">
          <div class="user-detail-title">
            <strong>{{ item.displayName }}</strong>
            <el-tag :type="statusTagType(item.status)" effect="plain" size="small">
              {{ statusLabels[item.status] }}
            </el-tag>
          </div>
          <span class="code-pill">{{ item.username }}</span>
        </div>
      </div>

      <el-descriptions :column="1" border>
        <el-descriptions-item label="账号">
          <span class="code-pill">{{ item.username }}</span>
        </el-descriptions-item>
        <el-descriptions-item label="姓名">{{ item.displayName }}</el-descriptions-item>
        <el-descriptions-item label="状态">{{ statusLabels[item.status] }}</el-descriptions-item>
        <el-descriptions-item label="机构">{{ item.institutionName }}</el-descriptions-item>
        <el-descriptions-item label="部门">{{
          item.departmentName || '机构直属'
        }}</el-descriptions-item>
        <el-descriptions-item label="邮箱">{{ item.email || '未填写' }}</el-descriptions-item>
        <el-descriptions-item label="电话">{{ item.phone || '未填写' }}</el-descriptions-item>
        <el-descriptions-item label="状态原因">{{
          item.statusReason || '无'
        }}</el-descriptions-item>
        <el-descriptions-item label="说明">{{ item.description || '无' }}</el-descriptions-item>
      </el-descriptions>

      <UserRolesPanel v-if="can('rbac.member.read')" :user-id="props.id" />
      <UserCredentialCard :user-id="props.id" />

      <section class="detail-section">
        <h3>组织归属历史</h3>
        <el-table :data="history" empty-text="暂无归属历史">
          <el-table-column label="原机构ID" min-width="150">
            <template #default="{ row }">
              <span v-if="row.from_institution_id" class="code-pill">{{
                row.from_institution_id
              }}</span>
              <span v-else class="muted">—</span>
            </template>
          </el-table-column>
          <el-table-column label="目标机构ID" min-width="150">
            <template #default="{ row }">
              <span v-if="row.to_institution_id" class="code-pill">{{
                row.to_institution_id
              }}</span>
              <span v-else class="muted">—</span>
            </template>
          </el-table-column>
          <el-table-column label="目标部门" prop="to_department_name" min-width="120" />
          <el-table-column label="原因" prop="reason" />
          <el-table-column label="时间" min-width="160">
            <template #default="{ row }">
              <span class="tabular-num">{{ displayTime(row.changed_at) }}</span>
            </template>
          </el-table-column>
        </el-table>
        <el-pagination
          v-model:current-page="pageNum"
          :total="total"
          :page-size="20"
          layout="total, prev, pager, next"
          style="margin-top: 12px"
          @current-change="changePage"
        />
      </section>

      <section class="detail-section">
        <h3>最近操作记录</h3>
        <el-table :data="audits" empty-text="暂无操作记录">
          <el-table-column label="操作">
            <template #default="{ row }">{{ actionLabels[row.action] || row.action }}</template>
          </el-table-column>
          <el-table-column label="操作者" prop="actor" />
          <el-table-column label="时间" min-width="175">
            <template #default="{ row }">
              <span class="tabular-num">{{ displayTime(row.occurredAt) }}</span>
            </template>
          </el-table-column>
        </el-table>
      </section>
    </div>
  </el-drawer>
</template>

<style scoped>
.user-detail-body {
  display: grid;
  gap: 16px;
}
.user-detail-hero {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 14px;
  border-radius: var(--workbench-radius);
  border: 1px solid var(--border);
  background: var(--workbench-subtle);
}
.user-detail-meta {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
}
.user-detail-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 15px;
  color: var(--text);
}
.detail-section h3 {
  margin: 0 0 10px;
  font-size: 14px;
  font-weight: 650;
  color: var(--text);
}
</style>
