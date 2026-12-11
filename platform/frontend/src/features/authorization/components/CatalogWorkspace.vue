<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { functionCatalog, apiCatalog, mountPage } from '../catalog-api'
import type { FunctionRow, ApiRow } from '../catalog-api'
import MenuParentSelect from './MenuParentSelect.vue'
import { can } from '../composables/useAccess'
const moduleNames: Record<string, string> = {
  organization: '组织管理',
  user: '用户管理',
  security: '认证管理',
  authorization: '菜单与角色',
}
const props = defineProps<{ mode: 'functions' | 'apis'; parentId: string | null }>()
const emit = defineEmits<{ changed: []; locate: [id: string] }>()
const filter = reactive({
  keyword: '',
  module: '',
  status: '',
  method: '',
  accessKind: '',
  pageNum: 1,
  pageSize: 20,
})
const functions = ref<FunctionRow[]>([]),
  apis = ref<ApiRow[]>([]),
  total = ref(0),
  revision = ref(''),
  busy = ref(false),
  error = ref(''),
  mounting = ref(false),
  saving = ref(false)
const form = reactive({
  pageKey: '',
  parentId: props.parentId as string | null,
  name: '',
  iconKey: 'Folder',
  sortOrder: 0,
  hidden: false,
  reason: '',
})
const formRef = ref<FormInstance>()
const rules: FormRules<typeof form> = {
  name: [
    { required: true, whitespace: true, max: 64, message: '请输入1—64字显示名称', trigger: 'blur' },
  ],
  reason: [
    {
      required: true,
      whitespace: true,
      min: 2,
      max: 200,
      message: '请填写2—200字的添加原因',
      trigger: 'blur',
    },
  ],
}
let generation = 0
/** 分页只读取当前版本，过时响应不能覆盖最新筛选。 */
async function load() {
  const current = ++generation
  busy.value = true
  error.value = ''
  try {
    if (props.mode === 'functions') {
      const p = await functionCatalog({ ...filter })
      if (current !== generation) return
      functions.value = p.items
      total.value = p.total
      revision.value = p.catalogRevision
    } else {
      const p = await apiCatalog({ ...filter })
      if (current !== generation) return
      apis.value = p.items
      total.value = p.total
    }
  } catch (e) {
    if (current === generation) error.value = e instanceof Error ? e.message : '目录加载失败'
  } finally {
    if (current === generation) busy.value = false
  }
}
function search() {
  filter.pageNum = 1
  void load()
}
function open(row: FunctionRow) {
  Object.assign(form, {
    pageKey: row.page.pageKey,
    parentId: props.parentId,
    name: row.page.name,
    iconKey: 'Folder',
    sortOrder: 0,
    hidden: false,
    reason: '',
  })
  error.value = ''
  mounting.value = true
}
async function mount() {
  if (!(await formRef.value?.validate().catch(() => false))) return
  saving.value = true
  error.value = ''
  try {
    await mountPage({
      ...form,
      name: form.name.trim(),
      reason: form.reason.trim(),
      catalogRevision: revision.value,
    })
    mounting.value = false
    ElMessage.success('页面已添加；未自动分配角色，请在角色权限中明确授予')
    emit('changed')
    await load()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '添加失败，已保留输入，请刷新确认状态'
  } finally {
    saving.value = false
  }
}
watch(
  () => props.mode,
  () => {
    Object.assign(filter, {
      keyword: '',
      module: '',
      status: '',
      method: '',
      accessKind: '',
      pageNum: 1,
    })
    void load()
  },
)
onMounted(load)
</script>
<template>
  <section class="catalog-workspace" v-loading="busy">
    <el-alert
      :title="
        mode === 'functions'
          ? '这里列出当前版本已交付功能。新页面发布后自动出现，再选择目录添加；添加菜单不会自动授权。'
          : '接口由实际映射与代码访问声明自动登记。安全规则随版本交付，本页只读。'
      "
      type="info"
      :closable="false"
    />
    <el-alert v-if="error" :title="error" role="alert" type="error" :closable="false" />
    <el-form inline @submit.prevent="search" class="filters">
      <el-form-item label="搜索"
        ><el-input
          v-model="filter.keyword"
          class="filter-keyword"
          :maxlength="96"
          :placeholder="mode === 'functions' ? '搜索功能中文名称' : '搜索接口路径或操作名称'"
          clearable
          @clear="search"
      /></el-form-item>
      <el-form-item label="模块"
        ><el-select
          v-model="filter.module"
          clearable
          @clear="search"
          placeholder="全部模块"
          style="width: 150px"
          ><el-option label="组织管理" value="organization" /><el-option
            label="用户管理"
            value="user" /><el-option label="认证管理" value="security" /><el-option
            label="菜单与角色"
            value="authorization" /></el-select
      ></el-form-item>
      <el-form-item v-if="mode === 'functions'" label="菜单状态"
        ><el-select v-model="filter.status" clearable @clear="search" style="width: 150px"
          ><el-option label="待添加" value="UNMOUNTED" /><el-option
            label="已添加"
            value="MOUNTED" /></el-select
      ></el-form-item>
      <template v-else
        ><el-form-item label="方法"
          ><el-select v-model="filter.method" clearable @clear="search" style="width: 110px"
            ><el-option
              v-for="m in ['GET', 'POST', 'PUT', 'PATCH', 'DELETE']"
              :key="m"
              :value="m"
              :label="m" /></el-select></el-form-item
        ><el-form-item label="访问类型"
          ><el-select v-model="filter.accessKind" clearable @clear="search" style="width: 140px"
            ><el-option label="公开访问" value="PUBLIC" /><el-option
              label="本人访问"
              value="SELF" /><el-option
              label="业务操作"
              value="PROTECTED" /></el-select></el-form-item
      ></template>
      <el-form-item
        ><el-button native-type="submit" type="primary">查询</el-button
        ><el-button @click="load">刷新本版本列表</el-button></el-form-item
      >
    </el-form>
    <el-table
      v-if="mode === 'functions'"
      :data="functions"
      row-key="page.pageKey"
      empty-text="本版本暂无匹配功能。新页面需开发并发布后自动出现。"
    >
      <el-table-column type="expand"
        ><template #default="{ row }"
          ><div class="detail">
            <p>{{ row.page.description }}</p>
            <p>当前版本页面已就绪；关联操作由研发声明。</p>
            <el-table :data="row.page.actions"
              ><el-table-column prop="name" label="界面操作" /><el-table-column
                prop="permissionCode"
                label="业务操作编码（只读）"
            /></el-table></div></template
      ></el-table-column>
      <el-table-column prop="page.name" label="功能名称" min-width="160" /><el-table-column
        label="所属模块"
        min-width="130"
        ><template #default="{ row }">{{
          moduleNames[row.page.module] || row.page.module
        }}</template></el-table-column
      ><el-table-column label="页面状态"
        ><template #default><el-tag type="success">已发布</el-tag></template></el-table-column
      >
      <el-table-column label="菜单状态" min-width="180"
        ><template #default="{ row }">{{
          row.menu ? row.menu.name : '尚未添加到菜单'
        }}</template></el-table-column
      ><el-table-column label="操作数" width="90"
        ><template #default="{ row }">{{ row.page.actions.length }}</template></el-table-column
      >
      <el-table-column label="维护" width="160"
        ><template #default="{ row }"
          ><el-button
            v-if="!row.menu && can('menu.create')"
            v-action="'menu.create'"
            link
            type="primary"
            @click="open(row)"
            >添加到菜单</el-button
          ><el-button v-else-if="row.menu" link @click="emit('locate', row.menu.id)"
            >定位现有菜单</el-button
          ></template
        ></el-table-column
      >
    </el-table>
    <el-table
      v-else
      :data="apis"
      row-key="binding.handler"
      empty-text="暂无匹配接口，可调整筛选后查询"
    >
      <el-table-column type="expand"
        ><template #default="{ row }"
          ><div class="detail">
            <p>实现标识：{{ row.binding.handler }}</p>
            <p>业务操作：{{ row.operation?.name || '不参与角色授权' }}</p>
            <p>
              资源类别：{{ row.operation?.resourceType || '由公开/本人访问契约限定' }}；风险：{{
                row.operation?.risk === 'HIGH' ? '高风险，需近期认证' : '普通'
              }}
            </p>
            <p v-if="row.operation?.dataMode === 'SCOPED'">
              资源范围尚待F05接入，自定义角色当前保持拒绝。
            </p>
          </div></template
        ></el-table-column
      >
      <el-table-column prop="binding.name" label="接口名称" min-width="180" /><el-table-column
        prop="binding.method"
        label="方法"
        width="90"
      /><el-table-column prop="binding.path" label="接口路径" min-width="300" /><el-table-column
        label="业务操作"
        min-width="180"
        ><template #default="{ row }">{{
          row.operation?.name || '不参与角色授权'
        }}</template></el-table-column
      ><el-table-column label="访问类型" width="120"
        ><template #default="{ row }">{{
          { PUBLIC: '公开访问', SELF: '本人访问', PROTECTED: '业务操作' }[
            row.binding.kind as 'PUBLIC' | 'SELF' | 'PROTECTED'
          ]
        }}</template></el-table-column
      >
    </el-table>
    <el-pagination
      v-model:current-page="filter.pageNum"
      v-model:page-size="filter.pageSize"
      :total="total"
      :page-sizes="[10, 20, 50, 100]"
      layout="total,sizes,prev,pager,next"
      @current-change="load"
      @size-change="search"
    />
    <el-dialog
      v-model="mounting"
      title="添加功能页面"
      width="min(600px, calc(100vw - 32px))"
      destroy-on-close
    >
      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        @submit.prevent="mount"
      >
        <el-form-item label="已选择功能"
          ><p>{{ form.pageKey }}（当前版本已发布）</p></el-form-item
        >
        <el-form-item label="上级目录"
          ><MenuParentSelect v-model="form.parentId" type="PAGE"
        /></el-form-item>
        <el-form-item label="显示名称" prop="name"
          ><el-input
            v-model="form.name"
            :maxlength="64"
            show-word-limit
            placeholder="请输入菜单中展示的中文名称"
        /></el-form-item>
        <el-form-item label="图标"
          ><el-select v-model="form.iconKey"
            ><el-option
              v-for="icon in [
                'Folder',
                'User',
                'OfficeBuilding',
                'Menu',
                'Lock',
                'Monitor',
                'Setting',
              ]"
              :key="icon"
              :value="icon"
              :label="icon" /></el-select
        ></el-form-item>
        <el-form-item label="排序"
          ><el-input-number v-model="form.sortOrder" :min="0" :max="99999"
        /></el-form-item>
        <el-form-item label="在导航中显示"
          ><el-switch v-model="form.hidden" :active-value="false" :inactive-value="true"
        /></el-form-item>
        <el-form-item label="添加原因" prop="reason"
          ><el-input
            v-model="form.reason"
            type="textarea"
            :maxlength="200"
            show-word-limit
            placeholder="请填写2—200字的添加原因"
        /></el-form-item>
        <el-alert v-if="error" :title="error" role="alert" type="error" :closable="false" />
        <el-button :disabled="saving" @click="mounting = false">取消</el-button
        ><el-button type="primary" native-type="submit" :loading="saving"
          >添加页面及其操作</el-button
        >
      </el-form>
    </el-dialog>
  </section>
</template>
<style scoped>
.filters {
  margin-top: 20px;
}
.detail {
  padding: 16px 28px;
}
.el-pagination {
  margin-top: 20px;
  flex-wrap: wrap;
}
.catalog-workspace {
  background: var(--el-bg-color);
  padding: 20px;
  border: 1px solid var(--el-border-color-light);
  border-radius: 10px;
}
</style>
