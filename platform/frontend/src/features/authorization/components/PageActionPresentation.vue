<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { pageActions, setActionPresentation, menuReferences } from '../catalog-api'
import type { Role } from '../role-types'
import type { MenuNode } from '../types'
import { can } from '../composables/useAccess'
const props = defineProps<{ pageId: string }>(),
  emit = defineEmits<{ changed: [] }>()
const page = ref<MenuNode>(),
  rows = ref<MenuNode[]>([]),
  error = ref(''),
  busy = ref(false),
  target = ref<MenuNode>(),
  reason = ref(''),
  saving = ref(false)
const references = ref<Pick<Role, 'id' | 'code' | 'name' | 'status' | 'kind'>[]>([]),
  referencePage = ref(1),
  referenceTotal = ref(0)
async function loadReferences() {
  try {
    const p = await menuReferences(props.pageId, referencePage.value)
    references.value = p.items
    referenceTotal.value = p.total
  } catch (e) {
    error.value = e instanceof Error ? e.message : '引用角色加载失败'
  }
}
async function load() {
  busy.value = true
  error.value = ''
  try {
    const result = await pageActions(props.pageId)
    page.value = result.page
    rows.value = result.items
  } catch (e) {
    error.value = e instanceof Error ? e.message : '操作展示加载失败'
  } finally {
    busy.value = false
  }
}
function prepare(row: MenuNode) {
  target.value = row
  reason.value = ''
  error.value = ''
}
async function save() {
  if (!page.value || !target.value) return
  if (reason.value.trim().length < 2) {
    error.value = '请填写2—200字的变更原因'
    return
  }
  saving.value = true
  try {
    await setActionPresentation(page.value, {
      actionKey: target.value.actionKey,
      hidden: !target.value.hidden,
      reason: reason.value.trim(),
    })
    target.value = undefined
    await load()
    emit('changed')
    window.dispatchEvent(new Event('navigation-changed'))
  } catch (e) {
    error.value = e instanceof Error ? e.message : '保存失败，已保留原因'
  } finally {
    saving.value = false
  }
}
onMounted(() => {
  void load()
  void loadReferences()
})
</script>
<template>
  <section v-loading="busy">
    <h3>{{ page?.name }} · 操作展示</h3>
    <el-alert
      title="按钮由已发布功能自动登记。隐藏只影响界面展示；撤销业务操作请到角色权限。"
      type="info"
      :closable="false"
    /><el-alert v-if="error" :title="error" type="error" :closable="false" role="alert" /><el-button
      v-if="error"
      @click="load"
      >刷新操作展示</el-button
    >
    <el-table :data="rows" row-key="id" empty-text="当前页面没有已发布按钮"
      ><el-table-column prop="name" label="界面操作" min-width="130" /><el-table-column
        label="展示状态"
        min-width="110"
        ><template #default="{ row }">{{
          row.hidden ? '已隐藏' : row.status === 'DISABLED' ? '已停用' : '允许展示'
        }}</template></el-table-column
      ><el-table-column label="关联业务操作" min-width="180"
        ><template #default="{ row }">{{ row.permissionCode }}</template></el-table-column
      ><el-table-column label="调整" width="100"
        ><template #default="{ row }"
          ><el-button
            v-if="can('menu.update')"
            :disabled="row.protectedNode || row.status === 'DISABLED'"
            link
            type="primary"
            @click="prepare(row)"
            >{{ row.hidden ? '显示' : '隐藏' }}</el-button
          ></template
        ></el-table-column
      ></el-table
    >
    <el-collapse
      ><el-collapse-item title="引用此页面的角色（只读）"
        ><el-table :data="references" row-key="id" empty-text="没有角色引用此页面"
          ><el-table-column prop="name" label="角色名称" /><el-table-column
            prop="code"
            label="角色编码"
          /><el-table-column label="状态"
            ><template #default="{ row }">{{
              row.status === 'ENABLED' ? '启用' : '停用'
            }}</template></el-table-column
          ></el-table
        ><el-pagination
          v-model:current-page="referencePage"
          :total="referenceTotal"
          :page-size="20"
          layout="total,prev,pager,next"
          @current-change="loadReferences" /></el-collapse-item
    ></el-collapse>
    <el-dialog
      :model-value="!!target"
      title="确认操作展示调整"
      append-to-body
      @close="target = undefined"
      ><p>{{ target?.name }}：{{ target?.hidden ? '恢复展示' : '隐藏按钮' }}，不改变接口使用权。</p>
      <el-form label-position="top"
        ><el-form-item label="变更原因" required
          ><el-input
            v-model="reason"
            type="textarea"
            :maxlength="200"
            show-word-limit
            placeholder="请填写2—200字的变更原因" /></el-form-item></el-form
      ><el-alert v-if="error" :title="error" role="alert" type="error" :closable="false" /><template
        #footer
        ><el-button :disabled="saving" @click="target = undefined">取消</el-button
        ><el-button type="primary" :loading="saving" @click="save">确认调整</el-button></template
      ></el-dialog
    >
  </section>
</template>
