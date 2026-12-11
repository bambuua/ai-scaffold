<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import type { FormInstance, FormRules } from 'element-plus'
import { createMenu, editMenu } from '../api'
import type { MenuNode, MenuType } from '../types'
import { routePages } from '../../../app/pageRegistry'
import MenuParentSelect from './MenuParentSelect.vue'
const props = defineProps<{ node?: MenuNode; parentId: string | null; initialType?: MenuType }>()
const emit = defineEmits<{ saved: []; cancel: [] }>()
const form = reactive({
  type: props.node?.type || props.initialType || ('DIRECTORY' as MenuType),
  name: props.node?.name || '',
  parentId: props.node?.parentId || props.parentId,
  routePath: props.node?.routePath || '',
  actionKey: props.node?.actionKey || '',
  iconKey: props.node?.iconKey || (null as string | null),
  sortOrder: props.node?.sortOrder || 0,
  hidden: props.node?.hidden || false,
  description: props.node?.description || (null as string | null),
})
const formRef = ref<FormInstance>(),
  busy = ref(false),
  error = ref('')
const route = computed(() => routePages[form.routePath.trim()])
const rules: FormRules = {
  name: [
    { required: true, whitespace: true, max: 64, message: '请输入1—64字显示名称', trigger: 'blur' },
  ],
  routePath: [
    {
      validator: (_rule, _value, callback) =>
        callback(
          form.type === 'PAGE' && !route.value
            ? new Error('当前版本未找到此页面，请核对路由地址')
            : undefined,
        ),
      trigger: 'change',
    },
  ],
  actionKey: [
    {
      validator: (_rule, _value, callback) =>
        callback(
          form.type === 'BUTTON' && !/^[a-z][a-z0-9._-]{2,95}$/.test(form.actionKey)
            ? new Error('请输入3—96位按钮标识，以小写字母开头，可含数字、点、下划线和短横线')
            : undefined,
        ),
      trigger: 'blur',
    },
  ],
}
watch(
  () => form.type,
  () => {
    if (props.node) return
    form.routePath = ''
    form.actionKey = ''
    form.parentId = null
    if (form.type === 'BUTTON') form.iconKey = null
  },
)
async function save() {
  if (!(await formRef.value?.validate().catch(() => false))) return
  busy.value = true
  error.value = ''
  try {
    if (props.node)
      await editMenu(props.node, {
        name: form.name.trim(),
        iconKey: form.iconKey,
        sortOrder: form.sortOrder,
        hidden: form.hidden,
        description: form.description,
        routePath: form.type === 'PAGE' ? form.routePath.trim() : null,
      })
    else
      await createMenu({
        ...form,
        code: null,
        name: form.name.trim(),
        pageKey: null,
        routePath: form.type === 'PAGE' ? form.routePath.trim() : null,
        actionKey: form.type === 'BUTTON' ? form.actionKey : null,
        status: 'ENABLED',
      })
    emit('saved')
  } catch (e) {
    error.value = e instanceof Error ? e.message : '保存失败，输入已保留'
  } finally {
    busy.value = false
  }
}
</script>
<template>
  <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @submit.prevent="save">
    <el-form-item label="节点类型" required
      ><el-radio-group v-model="form.type" :disabled="!!node"
        ><el-radio-button value="DIRECTORY">目录</el-radio-button
        ><el-radio-button value="PAGE">页面</el-radio-button
        ><el-radio-button value="BUTTON">按钮</el-radio-button></el-radio-group
      ></el-form-item
    >
    <el-form-item
      v-if="!node"
      :label="form.type === 'BUTTON' ? '所属页面' : '上级目录'"
      :required="form.type === 'BUTTON'"
    >
      <MenuParentSelect v-model="form.parentId" :type="form.type" />
    </el-form-item>
    <el-form-item v-else label="归属位置"
      >{{ node.ancestorPath.join(' / ') || '根目录' }}（通过调整层级修改）</el-form-item
    >
    <el-form-item label="显示名称" prop="name"
      ><el-input
        v-model="form.name"
        :maxlength="64"
        show-word-limit
        placeholder="请输入中文显示名称"
    /></el-form-item>
    <el-form-item v-if="form.type === 'PAGE'" label="页面路由" prop="routePath" required>
      <el-input
        v-model="form.routePath"
        :disabled="node?.protectedNode"
        :maxlength="128"
        placeholder="例如 /users"
      />
      <span v-if="route">当前前端已注册此路由</span>
      <span v-else-if="form.routePath">当前版本未找到此页面</span>
    </el-form-item>
    <el-form-item v-if="form.type === 'BUTTON'" label="按钮标识" prop="actionKey">
      <el-input
        v-model="form.actionKey"
        :disabled="!!node"
        :maxlength="96"
        placeholder="例如 user.create，与页面实际按钮标识一致"
      />
      <p>
        标识须与前端操作控件一致。仅新增记录不会凭空生成页面上的业务按钮；关联接口在保存后单独维护。
      </p>
    </el-form-item>
    <el-form-item v-if="form.type !== 'BUTTON'" label="图标"
      ><el-select v-model="form.iconKey" clearable placeholder="可选"
        ><el-option
          v-for="icon in ['User', 'OfficeBuilding', 'Menu', 'Setting', 'Lock', 'Monitor', 'Folder']"
          :key="icon"
          :value="icon"
          :label="icon" /></el-select
    ></el-form-item>
    <el-form-item label="排序"
      ><el-input-number v-model="form.sortOrder" :min="0" :max="99999"
    /></el-form-item>
    <el-form-item label="界面显示"
      ><el-switch
        v-model="form.hidden"
        :active-value="false"
        :inactive-value="true"
        :disabled="node?.protectedNode"
      />
      <p>显示与接口授权独立，隐藏不会撤销接口。</p></el-form-item
    >
    <el-form-item label="维护说明"
      ><el-input
        v-model="form.description"
        type="textarea"
        :maxlength="500"
        show-word-limit
        placeholder="可选，说明用途"
    /></el-form-item>
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <el-button @click="emit('cancel')" :disabled="busy">取消</el-button
    ><el-button type="primary" native-type="submit" :loading="busy">保存菜单</el-button>
  </el-form>
</template>
