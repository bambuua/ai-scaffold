<script setup lang="ts">
import { displayTime } from '../../../shared/time'
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { request, write } from '../../../shared/http/client'
import type { Page } from '../../../shared/types/page'
import { canApi } from '../../authorization/composables/useAccess'
import { rolePage } from '../../authorization/role-api'
import type { Role } from '../../authorization/role-types'
import type { Organization } from '../types/organization'

type Coverage = 'DIRECT' | 'SUBTREE'
type Status = 'ENABLED' | 'DISABLED'
interface Grant {
  id: string
  roleId: string
  roleName: string
  coverage: Coverage
  status: Status
  version: number
  updatedAt: string
  updatedBy: string
}
const props = defineProps<{ item: Organization }>()
const endpoint = '/api/v1/organization-role-grants'
const rows = ref<Grant[]>([]),
  candidates = ref<Role[]>([]),
  total = ref(0),
  pageNum = ref(1),
  rolePageNum = ref(1),
  roleTotal = ref(0),
  keyword = ref('')
const revision = ref(0),
  editing = ref<Grant>(),
  roleId = ref(''),
  coverage = ref<Coverage>('DIRECT'),
  status = ref<Status>('ENABLED')
const reason = ref(''),
  error = ref(''),
  busy = ref(false),
  editor = ref(false),
  revoking = ref(false)
const preview = ref<Page<{ id: string; name: string }>>()
async function load() {
  busy.value = true
  try {
    const query = new URLSearchParams({
      orgType: props.item.kind,
      orgId: props.item.id,
      pageNum: String(pageNum.value),
    })
    const result = await request<{ page: Page<Grant>; authRevision: number }>(
      endpoint + '?' + query,
    )
    rows.value = result.page.items
    total.value = result.page.total
    revision.value = result.authRevision
  } catch (e) {
    error.value = e instanceof Error ? e.message : '组织授权读取失败'
  } finally {
    busy.value = false
  }
}
async function loadRoles(number = 1) {
  try {
    const result = await rolePage({
      keyword: keyword.value,
      kind: 'CUSTOM',
      status: 'ENABLED',
      pageNum: number,
      pageSize: 10,
    })
    candidates.value = result.items
    roleTotal.value = result.total
    rolePageNum.value = number
  } catch (e) {
    error.value = e instanceof Error ? e.message : '候选角色读取失败'
  }
}
function open(row?: Grant, revoke = false) {
  editing.value = row
  roleId.value = row?.roleId || ''
  coverage.value = row?.coverage || 'DIRECT'
  status.value = row?.status || 'ENABLED'
  reason.value = ''
  error.value = ''
  revoking.value = revoke
  preview.value = undefined
  editor.value = true
  if (!row) void loadRoles()
}
async function sample(number = 1) {
  error.value = ''
  preview.value = undefined
  if (!roleId.value) {
    error.value = '请选择要授予的角色'
    return
  }
  try {
    preview.value = await write(endpoint + '/preview', {
      orgType: props.item.kind,
      orgId: props.item.id,
      roleId: roleId.value,
      coverage: coverage.value,
      pageNum: number,
      pageSize: 10,
    })
  } catch (e) {
    error.value = e instanceof Error ? e.message : '覆盖预览失败'
  }
}
function prepare() {
  if (!roleId.value || reason.value.trim().length < 2) {
    error.value = '请选择角色并填写至少2字原因'
    return
  }
  void save()
}
async function save() {
  busy.value = true
  error.value = ''
  try {
    const common = {
      reason: reason.value.trim(),
      authRevision: revision.value,
    }
    if (editing.value) {
      const payload = revoking.value
        ? common
        : { ...common, coverage: coverage.value, status: status.value }
      await write(endpoint + '/' + editing.value.id, payload, revoking.value ? 'DELETE' : 'PUT', {
        'If-Match': `"${editing.value.version}"`,
      })
    } else {
      await write(endpoint, {
        orgType: props.item.kind,
        orgId: props.item.id,
        roleId: roleId.value,
        coverage: coverage.value,
        ...common,
      })
    }
    editor.value = false
    ElMessage.success('组织授权已更新')
    await load()
    window.dispatchEvent(new Event('navigation-changed'))
  } catch (e) {
    error.value = e instanceof Error ? e.message : '保存失败，草稿已保留'
  } finally {
    busy.value = false
  }
}
onMounted(load)
</script>
<template>
  <section v-loading="busy">
    <p>
      授权对象：{{ item.name }}（{{
        item.kind === 'INSTITUTION' ? '机构' : '部门'
      }}）。成员按当前归属获得角色，能访问的数据仍由角色的数据范围决定。
    </p>
    <el-alert v-if="error && !editor" :title="error" type="error" :closable="false" />
    <el-button
      v-if="canApi('POST', endpoint)"
      type="primary"
      :disabled="item.status !== 'ACTIVE'"
      @click="open()"
      >新增组织授权</el-button
    >
    <el-table :data="rows" empty-text="暂无组织授予">
      <el-table-column prop="roleName" label="角色" />
      <el-table-column label="覆盖方式"
        ><template #default="{ row }">{{
          row.coverage === 'DIRECT' ? '仅本级' : '包含下级'
        }}</template></el-table-column
      >
      <el-table-column label="状态"
        ><template #default="{ row }">{{
          row.status === 'ENABLED' ? '启用' : '停用'
        }}</template></el-table-column
      >
      <el-table-column label="更新时间" min-width="170"
        ><template #default="{ row }">{{ displayTime(row.updatedAt) }}</template></el-table-column
      >
      <el-table-column label="操作" min-width="110"
        ><template #default="{ row }"
          ><el-button v-if="canApi('PUT', endpoint + '/{id}')" link @click="open(row)"
            >编辑</el-button
          ><el-button
            v-if="canApi('DELETE', endpoint + '/{id}')"
            link
            type="danger"
            @click="open(row, true)"
            >撤销</el-button
          ></template
        ></el-table-column
      >
    </el-table>
    <el-pagination
      v-model:current-page="pageNum"
      :page-size="20"
      :total="total"
      layout="total,prev,next"
      @current-change="load"
    />
    <el-dialog
      v-model="editor"
      :title="revoking ? '撤销组织授权' : editing ? '编辑组织授权' : '新增组织授权'"
      append-to-body
      width="min(700px,94vw)"
    >
      <el-alert v-if="error" :title="error" type="error" :closable="false" />
      <p v-if="editing">角色：{{ editing.roleName }}</p>
      <p v-if="revoking">撤销此组织来源后，直接授予或来自其他组织的有效来源仍可生效。</p>
      <template v-else>
        <el-form label-position="top">
          <el-form-item v-if="!editing" label="角色" required>
            <el-input
              v-model="keyword"
              placeholder="搜索角色名称或编码"
              @keyup.enter="loadRoles()"
            />
            <el-button @click="loadRoles()">查询候选角色</el-button>
            <el-radio-group v-model="roleId" @change="preview = undefined">
              <el-radio v-for="role in candidates" :key="role.id" :value="role.id">{{
                role.name
              }}</el-radio>
            </el-radio-group>
            <el-pagination
              :current-page="rolePageNum"
              :page-size="10"
              :total="roleTotal"
              layout="total,prev,next"
              @current-change="loadRoles"
            />
          </el-form-item>
          <el-form-item label="覆盖方式"
            ><el-radio-group v-model="coverage" @change="preview = undefined"
              ><el-radio value="DIRECT">仅本级</el-radio
              ><el-radio value="SUBTREE">包含下级</el-radio></el-radio-group
            ></el-form-item
          >
          <el-form-item v-if="editing" label="状态"
            ><el-radio-group v-model="status"
              ><el-radio value="ENABLED">启用</el-radio
              ><el-radio value="DISABLED">停用</el-radio></el-radio-group
            ></el-form-item
          >
        </el-form>
        <el-button @click="sample()">预览覆盖成员</el-button>
        <template v-if="preview">
          <p>当前覆盖 {{ preview.total }} 人。未来符合条件的移入或新增成员也会获得此角色。</p>
          <el-table :data="preview.items" empty-text="当前无匹配成员"
            ><el-table-column prop="name" label="成员姓名"
          /></el-table>
          <el-pagination
            :current-page="preview.pageNum"
            :page-size="10"
            :total="preview.total"
            layout="prev,next"
            @current-change="sample"
          />
        </template>
      </template>
      <el-form label-position="top"
        ><el-form-item label="变更原因" required
          ><el-input v-model="reason" maxlength="200" show-word-limit /></el-form-item
      ></el-form>
      <template #footer
        ><el-button @click="editor = false">取消</el-button
        ><el-button type="primary" :loading="busy" @click="prepare">确认提交</el-button></template
      >
    </el-dialog>
  </section>
</template>
