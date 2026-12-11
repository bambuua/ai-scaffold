<script setup lang="ts">
import { displayTime } from '../../../shared/time'
import { onMounted, ref } from 'vue'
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
    <el-alert v-if="error" :title="error" type="error" :closable="false" /><el-button
      v-if="error"
      @click="load"
      >重试</el-button
    >
    <div v-loading="busy" v-if="item">
      <el-descriptions :column="1" border
        ><el-descriptions-item label="账号">{{ item.username }}</el-descriptions-item
        ><el-descriptions-item label="姓名">{{ item.displayName }}</el-descriptions-item
        ><el-descriptions-item label="状态">{{ statusLabels[item.status] }}</el-descriptions-item
        ><el-descriptions-item label="机构">{{ item.institutionName }}</el-descriptions-item
        ><el-descriptions-item label="部门">{{
          item.departmentName || '机构直属'
        }}</el-descriptions-item
        ><el-descriptions-item label="邮箱">{{ item.email || '未填写' }}</el-descriptions-item
        ><el-descriptions-item label="电话">{{ item.phone || '未填写' }}</el-descriptions-item
        ><el-descriptions-item label="状态原因">{{
          item.statusReason || '无'
        }}</el-descriptions-item
        ><el-descriptions-item label="说明">{{
          item.description || '无'
        }}</el-descriptions-item></el-descriptions
      >
      <UserRolesPanel v-if="can('rbac.member.read')" :user-id="props.id" />
      <UserCredentialCard :user-id="props.id" />
      <h3>组织归属历史</h3>
      <el-table :data="history" empty-text="暂无归属历史"
        ><el-table-column
          label="原机构ID"
          prop="from_institution_id"
          min-width="160"
        /><el-table-column
          label="目标机构ID"
          prop="to_institution_id"
          min-width="160"
        /><el-table-column
          label="目标部门"
          prop="to_department_name"
          min-width="120"
        /><el-table-column label="原因" prop="reason" /><el-table-column
          label="时间"
          min-width="160"
          ><template #default="{ row }">{{
            displayTime(row.changed_at)
          }}</template></el-table-column
        ></el-table
      >
      <el-pagination
        v-model:current-page="pageNum"
        :total="total"
        :page-size="20"
        layout="total, prev, pager, next"
        @current-change="changePage"
      />
      <h3>最近操作记录</h3>
      <el-table :data="audits" empty-text="暂无操作记录"
        ><el-table-column label="操作"
          ><template #default="{ row }">{{
            actionLabels[row.action] || row.action
          }}</template></el-table-column
        ><el-table-column label="操作者" prop="actor" /><el-table-column
          label="时间"
          min-width="180"
          ><template #default="{ row }">{{
            displayTime(row.occurredAt)
          }}</template></el-table-column
        ></el-table
      >
    </div>
  </el-drawer>
</template>
