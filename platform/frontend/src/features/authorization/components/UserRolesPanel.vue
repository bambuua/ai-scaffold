<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { userRoles, rolePage, saveUserRoles } from '../role-api'
import type { Role } from '../role-types'
import { canApi } from '../composables/useAccess'
import UserPermissionSources from './UserPermissionSources.vue'
import StateBanner from '../../../shared/ui/StateBanner.vue'
const props = defineProps<{ userId: string }>()
const selected = ref<string[]>([]),
  current = ref<Role[]>([]),
  options = ref<Role[]>([]),
  revision = ref(0),
  error = ref(''),
  reason = ref(''),
  busy = ref(false),
  preview = ref(false),
  optionPage = ref(1),
  optionTotal = ref(0),
  keyword = ref('')
async function search(value = '') {
  keyword.value = value
  optionPage.value = 1
  options.value = []
  await loadOptions()
}
async function loadOptions() {
  try {
    const p = await rolePage({
      kind: 'CUSTOM',
      keyword: keyword.value,
      pageNum: optionPage.value,
      pageSize: 100,
    })
    options.value = [
      ...new Map(
        [...options.value, ...p.items, ...current.value.filter((r) => r.kind === 'CUSTOM')].map(
          (r) => [r.id, r],
        ),
      ).values(),
    ]
    optionTotal.value = p.total
  } catch (e) {
    error.value = e instanceof Error ? e.message : '角色候选读取失败'
  }
}
async function more() {
  optionPage.value++
  await loadOptions()
}
async function load() {
  try {
    const value = await userRoles(props.userId)
    current.value = value.roles
    selected.value = value.roles.filter((r) => r.kind === 'CUSTOM').map((r) => r.id)
    revision.value = value.authRevision
    if (canApi('PUT', '/api/v1/users/{id}/roles')) await search()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '用户角色读取失败'
  }
}
function prepare() {
  error.value = ''
  if (reason.value.trim().length < 2) {
    error.value = '请填写2—200字变更原因'
    return
  }
  preview.value = true
}
async function save() {
  busy.value = true
  error.value = ''
  try {
    await saveUserRoles(props.userId, revision.value, {
      roleIds: selected.value,
      reason: reason.value.trim(),
    })
    preview.value = false
    await load()
    window.dispatchEvent(new Event('navigation-changed'))
    ElMessage.success('角色关联已更新，下一请求生效')
  } catch (e) {
    error.value = e instanceof Error ? e.message : '保存失败，已保留选择；请刷新版本后重新核对'
  } finally {
    busy.value = false
  }
}
onMounted(load)
</script>
<template>
  <section class="user-roles" v-loading="busy">
    <h3>用户角色</h3>
    <StateBanner :message="error" show-retry retry-label="重新加载角色（替换未提交选择）" @retry="load" /><el-empty
      v-if="!current.length"
      description="尚未授予角色，普通登录只具备本人账户能力"
    />
    <div class="role-tags">
      <el-tag v-for="r in current" :key="r.id" :type="r.status === 'ENABLED' ? 'success' : 'info'"
        >{{ r.name }}（{{ r.code }}）{{ r.status === 'DISABLED' ? ' · 已停用' : '' }}</el-tag
      >
    </div>
    <UserPermissionSources :user-id="userId" />
    <p>数据访问以接口和角色的数据范围配置为准。</p>
    <template v-if="canApi('PUT', '/api/v1/users/{id}/roles')"
      ><el-form label-position="top"
        ><el-form-item label="普通角色集合"
          ><el-select
            v-model="selected"
            multiple
            filterable
            remote
            :remote-method="search"
            :multiple-limit="20"
            placeholder="搜索角色名称或编码，可多选"
            ><el-option
              v-for="r in options"
              :key="r.id"
              :value="r.id"
              :label="`${r.name}（${r.code}）${r.status === 'DISABLED' ? ' · 已停用' : ''}`"
              :disabled="r.status === 'DISABLED' && !selected.includes(r.id)"
            /><template #footer
              ><el-button v-if="optionPage * 100 < optionTotal" text @click="more"
                >加载更多角色</el-button
              ></template
            ></el-select
          ></el-form-item
        ><el-form-item label="变更原因" required
          ><el-input
            v-model="reason"
            type="textarea"
            :maxlength="200"
            show-word-limit
            placeholder="请填写2—200字，说明本次授予或撤销的依据" /></el-form-item></el-form
      ><el-button v-action="'rbac.user.roles'" type="primary" @click="prepare"
        >预览普通角色变更</el-button
      ></template
    ><el-dialog v-model="preview" append-to-body title="确认普通角色变更" width="min(560px,95vw)"
      ><p>
        原角色：{{
          current
            .filter((r) => r.kind === 'CUSTOM')
            .map((r) => r.name + '（' + r.code + '）')
            .join('、') || '无'
        }}
      </p>
      <p>
        新角色：{{
          selected.map((id) => options.find((r) => r.id === id)?.name || id).join('、') || '无'
        }}
      </p>
      <template #footer
        ><el-button @click="preview = false">返回修改</el-button
        ><el-button type="primary" @click="save">确认保存角色</el-button></template
      ></el-dialog
    >
  </section>
</template>
<style scoped>
.user-roles {
  margin: 24px 0;
  padding: 20px;
  border: 1px solid var(--border);
  border-radius: var(--workbench-radius);
  background: var(--workbench-surface);
}
.role-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.user-roles p {
  color: var(--el-text-color-regular);
  font-size: 13px;
  line-height: 1.6;
}
.el-select {
  width: 100%;
}
</style>
