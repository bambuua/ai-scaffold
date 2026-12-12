<script setup lang="ts">
import { displayTime } from '../../../shared/time'
import { onMounted, ref } from 'vue'
import { canApi } from '../../authorization/composables/useAccess'
import OrganizationRoleGrants from './OrganizationRoleGrants.vue'
import { audits } from '../api/organization'
import { users } from '../../user/api/user'
import type { UserAccount } from '../../user/types/user'
import type { Organization, AuditEntry } from '../types/organization'

const props = defineProps<{ item: Organization }>()
const emit = defineEmits<{ close: [] }>()
const entries = ref<AuditEntry[]>([])
const error = ref('')
const loading = ref(false)
const members = ref<UserAccount[]>([])
const memberTotal = ref(0)
const memberPage = ref(1)
const memberError = ref('')

async function loadMembers() {
  try {
    const page = await users({
      institutionId: props.item.institutionId,
      includeSubInstitutions: false,
      departmentId: props.item.kind === 'DEPARTMENT' ? props.item.id : undefined,
      directOnly: props.item.kind === 'INSTITUTION',
      pageNum: memberPage.value,
      pageSize: 20,
    })
    members.value = page.items
    memberTotal.value = page.total
  } catch (e) {
    memberError.value = e instanceof Error ? e.message : '成员加载失败'
  }
}

async function load() {
  loading.value = true
  try {
    entries.value = await audits(props.item.id)
  } catch (e) {
    error.value = e instanceof Error ? e.message : '操作记录加载失败'
  } finally {
    loading.value = false
  }
}

const actionLabels: Record<string, string> = {
  CREATED: '新增',
  UPDATED: '编辑',
  MOVED: '调整上级',
  ENABLED: '启用',
  DISABLED: '停用',
  DELETED: '删除',
}
const resultLabels: Record<string, string> = { SUCCESS: '成功', REJECTED: '拒绝', FAILED: '失败' }

onMounted(loadMembers)
onMounted(load)
</script>

<template>
  <el-drawer
    :model-value="true"
    :title="item.name"
    size="min(780px, 100vw)"
    @close="emit('close')"
  >
    <div class="detail-summary">
      <el-tag type="primary" effect="plain">
        {{ item.kind === 'INSTITUTION' ? '机构' : '部门' }}
      </el-tag>
      <el-tag :type="item.status === 'ACTIVE' ? 'success' : 'info'" effect="plain">
        {{ item.status === 'ACTIVE' ? '启用' : '停用' }}
      </el-tag>
      <span class="code-pill">{{ item.code }}</span>
    </div>

    <el-tabs>
      <el-tab-pane v-if="canApi('GET', '/api/v1/organization-role-grants')" label="角色授权" lazy>
        <OrganizationRoleGrants :item="item" />
      </el-tab-pane>
      <el-tab-pane label="基本信息">
        <el-descriptions :column="2" border>
          <el-descriptions-item label="编码">{{ item.code }}</el-descriptions-item>
          <el-descriptions-item label="状态">{{
            item.status === 'ACTIVE' ? '启用' : '停用'
          }}</el-descriptions-item>
          <el-descriptions-item label="类型">{{ item.typeCode || '未设置' }}</el-descriptions-item>
          <el-descriptions-item label="层级">{{ item.path.length }}</el-descriptions-item>
          <el-descriptions-item label="直属下级">{{ item.childCount }}</el-descriptions-item>
          <el-descriptions-item v-if="item.kind === 'INSTITUTION'" label="所属部门">{{
            item.departmentCount
          }}</el-descriptions-item>
          <el-descriptions-item label="版本">{{ item.version }}</el-descriptions-item>
          <el-descriptions-item label="创建时间">{{
            displayTime(item.createdAt)
          }}</el-descriptions-item>
          <el-descriptions-item label="更新时间">{{
            displayTime(item.updatedAt)
          }}</el-descriptions-item>
          <el-descriptions-item :span="2" label="描述">{{
            item.description || '未填写'
          }}</el-descriptions-item>
        </el-descriptions>
      </el-tab-pane>
      <el-tab-pane label="成员">
        <el-alert v-if="memberError" :title="memberError" type="error" :closable="false" />
        <el-table :data="members" empty-text="暂无直属成员">
          <el-table-column label="账号" prop="username" />
          <el-table-column label="姓名" prop="displayName" />
        </el-table>
        <el-pagination
          v-model:current-page="memberPage"
          :total="memberTotal"
          :page-size="20"
          layout="total, prev, pager, next"
          @current-change="loadMembers"
        />
      </el-tab-pane>
      <el-tab-pane label="操作记录">
        <el-alert v-if="error" :title="error" type="error" :closable="false" />
        <el-table v-loading="loading" :data="entries">
          <el-table-column prop="actor" label="操作人" width="110" />
          <el-table-column label="操作" width="110">
            <template #default="{ row }">{{ actionLabels[row.action] || '其他操作' }}</template>
          </el-table-column>
          <el-table-column label="结果" width="90">
            <template #default="{ row }">
              <el-tag :type="row.result === 'SUCCESS' ? 'success' : 'danger'" effect="plain">
                {{ resultLabels[row.result] || '未知' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="时间" min-width="170">
            <template #default="{ row }">{{ displayTime(row.occurredAt) }}</template>
          </el-table-column>
          <el-table-column label="追踪记录" width="100">
            <template #default="{ row }">
              <RouterLink
                v-if="row.traceId && canApi('GET', '/api/v1/audit-logs')"
                :to="{ path: '/audit-logs', query: { traceId: row.traceId } }"
                >查看审计</RouterLink
              >
              <span v-else>—</span>
            </template>
          </el-table-column>
        </el-table>
        <p class="muted" style="margin-top: 12px; font-size: 12px">
          显示最近100条以内的记录，审计数据不可在此修改。
        </p>
      </el-tab-pane>
    </el-tabs>
  </el-drawer>
</template>

<style scoped>
.detail-summary {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 14px;
}
</style>
