<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { readResourceGrants, saveResourceGrants } from '../resource-api'
import type { ResourceGrants, ApiResource } from '../resource-api'
import type { MenuNode } from '../types'
const props = defineProps<{ roleId: string; editable: boolean }>()
const data = ref<ResourceGrants>(),
  menuIds = ref<string[]>([]),
  buttonIds = ref<string[]>([]),
  apiIds = ref<string[]>([])
const selectedNode = ref<TreeNode>(),
  allApis = ref(false),
  keyword = ref(''),
  selectedModule = ref<string | null>(),
  reason = ref(''),
  error = ref(''),
  busy = ref(false)
const preview = ref(false),
  copyDialog = ref(false),
  copyIds = ref<string[]>([])
interface TreeNode {
  id: string
  name: string
  type: MenuNode['type']
  children: TreeNode[]
}
/** 树只用于定位；勾选严格独立，不级联父节点、后代或接口。 */
const tree = computed(() => {
  const nodes = data.value?.nodes || []
  const build = (parent: string | null): TreeNode[] =>
    nodes
      .filter((n) => n.parentId === parent)
      .map((n) => ({
        id: n.id,
        name: n.name + (n.type === 'BUTTON' ? '（按钮）' : ''),
        type: n.type,
        children: build(n.id),
      }))
  return build(null)
})
const pointsByCode = computed(() => new Map(data.value?.points.map((point) => [point.code, point])))
const moduleLabels: Record<string, string> = {
  organization: '组织管理',
  user: '用户管理',
  security: '认证管理',
  authorization: '菜单与角色',
}
const modules = computed(() =>
  [
    ...new Set(
      (data.value?.apis || [])
        .map((api) => pointsByCode.value.get(api.permissionCode)?.module)
        .filter((module): module is string => !!module),
    ),
  ].sort(),
)
const apis = computed(() =>
  (data.value?.apis || []).filter(
    (a) =>
      (!selectedNode.value ||
        allApis.value ||
        (data.value?.bindings[selectedNode.value.id] || []).includes(a.id)) &&
      (!selectedModule.value ||
        pointsByCode.value.get(a.permissionCode)?.module === selectedModule.value) &&
      (!keyword.value.trim() ||
        (a.name + a.method + a.path).toLowerCase().includes(keyword.value.trim().toLowerCase())),
  ),
)
const copyCandidates = computed(() => {
  const linked = new Set(
    [...menuIds.value, ...buttonIds.value].flatMap((id) => data.value?.bindings[id] || []),
  )
  return (data.value?.apis || []).filter((a) => linked.has(a.id) && !apiIds.value.includes(a.id))
})
function selectable(a: ApiResource) {
  return a.enabled
}
const selectableIds = computed(() => apis.value.filter(selectable).map((api) => api.id))
const selectedResultCount = computed(() => {
  const selected = new Set(apiIds.value)
  return selectableIds.value.filter((id) => selected.has(id)).length
})
/** 批量操作仅修改当前筛选结果中的可授权接口。 */
function selectResults() {
  apiIds.value = [...new Set([...apiIds.value, ...selectableIds.value])]
}
function clearResults() {
  const results = new Set(selectableIds.value)
  apiIds.value = apiIds.value.filter((id) => !results.has(id))
}
function checkMenu(_node: TreeNode, state: { checkedKeys: string[] }) {
  const checked = new Set(state.checkedKeys)
  const nodes = data.value?.nodes.filter((n) => checked.has(n.id)) || []
  menuIds.value = nodes.filter((n) => n.type !== 'BUTTON').map((n) => n.id)
  buttonIds.value = nodes.filter((n) => n.type === 'BUTTON').map((n) => n.id)
}
function openCopy() {
  copyIds.value = []
  copyDialog.value = true
}
function applyCopy() {
  apiIds.value = [...new Set([...apiIds.value, ...copyIds.value])]
  copyDialog.value = false
}
async function load() {
  busy.value = true
  error.value = ''
  try {
    data.value = await readResourceGrants(props.roleId)
    menuIds.value = [...data.value.menuIds]
    buttonIds.value = [...data.value.buttonIds]
    apiIds.value = [...data.value.apiIds]
  } catch (e) {
    error.value = e instanceof Error ? e.message : '授权读取失败'
  } finally {
    busy.value = false
  }
}
function prepare() {
  if (reason.value.trim().length < 2) {
    error.value = '请填写2—200字授权原因'
    return
  }
  preview.value = true
}
function diff(next: string[], previous: string[] | undefined) {
  return {
    added: next.filter((id) => !previous?.includes(id)).length,
    removed: (previous || []).filter((id) => !next.includes(id)).length,
  }
}
/** 保存完整独立集合；关联变化或取消勾选均不隐式修改接口草稿。 */
async function save() {
  if (!data.value) return
  busy.value = true
  error.value = ''
  try {
    await saveResourceGrants(props.roleId, data.value.authRevision, {
      menuIds: menuIds.value,
      buttonIds: buttonIds.value,
      apiIds: apiIds.value,
      menuRevision: data.value.menuRevision,
      reason: reason.value.trim(),
    })

    preview.value = false
    ElMessage.success('三类授权已分别保存')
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
    <el-alert
      title="菜单决定入口，按钮决定操作展示，接口决定请求权限。三类分别勾选；接口执行仍校验业务和数据范围。"
      type="info"
      :closable="false"
    />
    <p v-if="!editable">内置角色只读，不能修改其受保护授权。</p>
    <p>
      菜单 {{ menuIds.length }} 项 · 按钮 {{ buttonIds.length }} 项 · 接口 {{ apiIds.length }} 项
    </p>
    <el-button v-if="editable" @click="openCopy">可选：复制已选菜单 / 按钮关联接口</el-button>
    <div class="grant-workspace">
      <section>
        <h3>菜单与按钮</h3>
        <el-tree
          v-if="data"
          :key="data.authRevision"
          :data="tree"
          node-key="id"
          :props="{ label: 'name', disabled: () => !editable }"
          show-checkbox
          check-strictly
          highlight-current
          :default-checked-keys="[...menuIds, ...buttonIds]"
          @check="checkMenu"
          @node-click="selectedNode = $event"
        />
      </section>
      <section>
        <h3>接口授权</h3>
        <p>{{ selectedNode ? selectedNode.name + ' · 关联接口' : '全部接口' }}</p>
        <el-checkbox v-if="selectedNode" v-model="allApis">显示全部接口</el-checkbox>
        <el-input
          v-model="keyword"
          clearable
          class="filter-keyword"
          placeholder="搜索接口名称、方法或路径"
          aria-label="筛选接口"
        />
        <el-select
          v-model="selectedModule"
          clearable
          placeholder="全部模块"
          aria-label="接口所属模块"
        >
          <el-option
            v-for="module in modules"
            :key="module"
            :value="module"
            :label="moduleLabels[module] || module"
          />
        </el-select>
        <div v-if="editable" class="api-bulk">
          <el-button @click="selectResults" :disabled="selectedResultCount === selectableIds.length"
            >全选当前结果</el-button
          >
          <el-button @click="clearResults" :disabled="!selectedResultCount">取消当前结果</el-button>
          <small
            >当前结果已选 {{ selectedResultCount }} / {{ selectableIds.length }} 个可授权接口</small
          >
        </div>
        <el-empty v-if="!apis.length" description="暂无匹配接口" />
        <el-checkbox-group v-model="apiIds" class="grant-list" :disabled="!editable">
          <el-checkbox
            v-for="a in apis"
            :key="a.id"
            :value="a.id"
            :disabled="!selectable(a) && !apiIds.includes(a.id)"
          >
            <span>{{ a.name }}</span><small
              >{{ a.method }} {{ a.path }}{{ selectable(a) ? '' : ' · 已停用' }}</small
            >
          </el-checkbox>
        </el-checkbox-group>
      </section>
    </div>
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <el-form v-if="editable" label-position="top"
      ><el-form-item label="授权变更原因" required>
        <el-input
          v-model="reason"
          :maxlength="200"
          show-word-limit
          placeholder="请填写2—200字变更原因"
        /> </el-form-item
      ><el-button type="primary" @click="prepare" :disabled="!data"
        >预览并保存授权</el-button
      ></el-form
    >
    <el-dialog
      v-model="copyDialog"
      title="选择本次复制的接口"
      append-to-body
      width="min(820px,94vw)"
    >
      <p>默认不选。仅追加本次勾选接口，之后可在接口授权页独立增删；取消不会修改草稿。</p>
      <el-checkbox-group v-model="copyIds" class="grant-list">
        <el-checkbox
          v-for="a in copyCandidates"
          :key="a.id"
          :value="a.id"
          :disabled="!selectable(a)"
          ><span>{{ a.name }}</span
          ><small>{{ a.method }} {{ a.path }}</small></el-checkbox
        >
      </el-checkbox-group>
      <el-empty v-if="!copyCandidates.length" description="没有尚未授予的关联接口" />
      <template #footer
        ><el-button @click="copyDialog = false">取消</el-button
        ><el-button type="primary" @click="applyCopy">追加所选接口到草稿</el-button></template
      >
    </el-dialog>
    <el-dialog v-model="preview" title="确认三类授权差异" append-to-body>
      <p>
        菜单：新增 {{ diff(menuIds, data?.menuIds).added }}，移除
        {{ diff(menuIds, data?.menuIds).removed }}
      </p>
      <p>
        按钮：新增 {{ diff(buttonIds, data?.buttonIds).added }}，移除
        {{ diff(buttonIds, data?.buttonIds).removed }}
      </p>
      <p>
        接口：新增 {{ diff(apiIds, data?.apiIds).added }}，移除
        {{ diff(apiIds, data?.apiIds).removed }}
      </p>
      <p>菜单和按钮的取消不会自动撤销接口；请确认上方接口差异符合预期。</p>
      <el-alert v-if="error" :title="error" type="error" :closable="false" />
      <template #footer
        ><el-button @click="preview = false">返回修改</el-button
        ><el-button type="primary" @click="save">确认保存</el-button></template
      >
    </el-dialog>
  </section>
</template>
<style scoped>
.grant-workspace {
  display: grid;
  grid-template-columns: minmax(220px, 1fr) minmax(0, 2fr);
  gap: 20px;
}
@media (max-width: 720px) {
  .grant-workspace {
    grid-template-columns: 1fr;
  }
}
.grant-list {
  display: flex;
  flex-direction: column;
  max-height: 480px;
  overflow: auto;
  margin: 12px 0;
}
.grant-list :deep(.el-checkbox) {
  min-height: 56px;
  height: auto;
  padding: 8px;
  margin: 0;
  border-bottom: 1px solid #e5e7eb;
}
small {
  display: block;
  color: #64748b;
  font-size: 12px;
}
</style>
