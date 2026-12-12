<script setup lang="ts">
import { computed, ref, watch, onBeforeUnmount } from 'vue'
import OrganizationSelector from '../../organization/components/OrganizationSelector.vue'
import { write } from '../../../shared/http/client'
import StateBanner from '../../../shared/ui/StateBanner.vue'

type Member = {
  id: string
  name: string
  code?: string
  institution?: string
  department?: string
  status?: string
}
const props = defineProps<{
  endpoint: string
  remote: boolean
  editable: boolean
  title: string
  group: { resourceType: string; scopeKind: string; includeDescendants: boolean }
  members: Member[]
  revision: number
  excluded: string[]
}>()
const emit = defineEmits<{ cancel: []; confirm: [ids: string[]] }>()
const keyword = ref(''),
  institution = ref<string | null>(null),
  department = ref<string | null>(null)
const page = ref(1),
  size = ref(20),
  rows = ref<Member[]>([]),
  total = ref(0)
const checked = ref(new Set<string>()),
  removed = ref(new Set<string>())
const busy = ref(false),
  error = ref('')
const user = computed(() => props.group.scopeKind === 'INSTANCE')
const all = computed(
  () => rows.value.length > 0 && rows.value.every((r) => checked.value.has(r.id)),
)
const selectedHere = computed(() => rows.value.filter((r) => checked.value.has(r.id)).length)
let sequence = 0
let timer: ReturnType<typeof window.setTimeout>
watch(
  institution,
  () => {
    department.value = null
  },
  { flush: 'sync' },
)
watch([keyword, institution, department, size], () => {
  page.value = 1
  refresh(300)
})
watch(page, () => refresh())
onBeforeUnmount(() => {
  window.clearTimeout(timer)
  sequence++
})
/** 忽略过期响应，避免快速切换组织时旧请求覆盖新列表。 */
function refresh(delay = 0) {
  window.clearTimeout(timer)
  const token = ++sequence
  busy.value = true
  error.value = ''
  timer = window.setTimeout(async () => {
    try {
      const query = keyword.value.trim()
      const excluded = [...props.excluded, ...removed.value]
      let result: { items: Member[]; total: number }
      if (props.remote) {
        result = await write(props.endpoint + '/members', {
          resourceType: props.group.resourceType,
          scopeKind: props.group.scopeKind,
          includeDescendants: props.group.includeDescendants,
          revision: props.revision,
          keyword: query,
          institutionId: institution.value,
          departmentId: department.value,
          excluded,
          pageNum: page.value,
          pageSize: size.value,
        })
      } else {
        // 草稿未持久化或当前账号只有摘要权限，只使用已有名称，不补查目录。
        const items = props.members.filter(
          (r) => !removed.value.has(r.id) && r.name.toLowerCase().includes(query.toLowerCase()),
        )
        result = {
          items: items.slice((page.value - 1) * size.value, page.value * size.value),
          total: items.length,
        }
      }
      if (token !== sequence) return
      total.value = result.total
      rows.value = result.items
      if (page.value > 1 && !rows.value.length)
        page.value = Math.max(1, Math.ceil(total.value / size.value))
    } catch (e) {
      if (token === sequence) {
        error.value = e instanceof Error ? e.message : '明细读取失败'
        rows.value = []
      }
    } finally {
      if (token === sequence) busy.value = false
    }
  }, delay)
}
function toggle(id: string, on: boolean) {
  if (on) checked.value.add(id)
  else checked.value.delete(id)
}
/** 暂存当前分组的移除项，返回上级草稿时才合并。 */
function remove(ids: string[]) {
  for (const id of ids) {
    removed.value.add(id)
    checked.value.delete(id)
  }
  refresh()
}
function undo() {
  removed.value.clear()
  refresh()
}
function reset() {
  keyword.value = ''
  institution.value = null
  department.value = null
  page.value = 1
  refresh()
}
refresh()
</script>
<template>
  <section class="scope-detail" @keydown.esc.stop.prevent="emit('cancel')">
    <div class="scope-tools">
      <strong>{{ title }} · 共 {{ members.length }} 项</strong
      ><el-button @click="emit('cancel')">返回规则</el-button>
    </div>
    <div class="scope-tools">
      <el-input
        v-model="keyword"
        maxlength="80"
        clearable
        placeholder="搜索已配置对象"
        @keyup.enter="refresh()"
      />
      <template v-if="remote && user">
        <OrganizationSelector v-model="institution" kind="INSTITUTION" placeholder="所属机构" />
        <OrganizationSelector
          v-model="department"
          kind="DEPARTMENT"
          :institution-id="institution || undefined"
          :disabled="!institution"
          placeholder="所属部门"
        />
      </template>
      <el-button @click="reset">重置</el-button>
    </div>
    <div v-if="editable" class="scope-tools">
      <span>已选 {{ checked.size }} 项，含页外 {{ checked.size - selectedHere }} 项</span>
      <el-button link :disabled="!checked.size" @click="checked.clear()">清空选择</el-button>
      <el-button link type="danger" :disabled="!checked.size || busy" @click="remove([...checked])"
        >批量移除</el-button
      >
    </div>
    <StateBanner :message="error" />
    <el-button v-if="error" @click="refresh()">重试</el-button>
    <el-table
      v-loading="busy"
      :data="rows"
      row-key="id"
      max-height="38vh"
      :empty-text="
        error ? '读取失败' : removed.size === members.length ? '全部对象待移除' : '没有匹配的对象'
      "
    >
      <el-table-column v-if="editable" width="52">
        <template #header
          ><el-checkbox
            aria-label="全选当前页"
            :model-value="all"
            :indeterminate="selectedHere > 0 && !all"
            @change="(value: unknown) => rows.forEach((r) => toggle(r.id, !!value))"
        /></template>
        <template #default="{ row }"
          ><el-checkbox
            :aria-label="'选择 ' + row.name"
            :model-value="checked.has(row.id)"
            @change="toggle(row.id, !!$event)"
        /></template>
      </el-table-column>
      <el-table-column :label="user ? '姓名' : '名称'" min-width="144" show-overflow-tooltip
        ><template #default="{ row }">{{ row.name || '对象已失效' }}</template></el-table-column
      >
      <template v-if="remote">
        <el-table-column
          prop="code"
          :label="user ? '账号' : '编码'"
          min-width="124"
          show-overflow-tooltip
        />
        <el-table-column
          prop="institution"
          :label="group.scopeKind === 'INSTITUTION' ? '上级机构' : '所属机构'"
          min-width="120"
          show-overflow-tooltip
        />
        <el-table-column
          v-if="group.scopeKind !== 'INSTITUTION'"
          prop="department"
          :label="user ? '所属部门' : '上级部门'"
          min-width="120"
          show-overflow-tooltip
        />
        <el-table-column label="状态" width="88"
          ><template #default="{ row }"
            ><el-tag :type="row.status === 'ACTIVE' ? 'success' : 'info'">{{
              row.status === 'ACTIVE' ? '正常' : '失效'
            }}</el-tag></template
          ></el-table-column
        >
      </template>
      <el-table-column v-if="editable" label="操作" width="80"
        ><template #default="{ row }"
          ><el-button link type="danger" @click="remove([row.id])">移除</el-button></template
        ></el-table-column
      >
    </el-table>
    <el-pagination
      v-model:current-page="page"
      v-model:page-size="size"
      :page-sizes="[20, 50, 100]"
      layout="total,sizes,prev,pager,next"
      :total="total"
    />
    <div v-if="editable" class="scope-tools">
      <span>{{
        removed.size === members.length ? '确认后移除整个分组' : '待移除 ' + removed.size + ' 项'
      }}</span>
      <el-button link :disabled="!removed.size" @click="undo">撤销移除</el-button>
      <el-button class="push" @click="emit('cancel')">取消</el-button>
      <el-button
        type="primary"
        :disabled="!removed.size || busy || !!error"
        @click="emit('confirm', [...removed])"
        >确认修改</el-button
      >
    </div>
  </section>
</template>
<style scoped>
.scope-detail {
  display: grid;
  gap: 16px;
  grid-template-columns: minmax(0, 1fr);
}
.scope-tools {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}
.scope-tools :is(.el-input, .selector) {
  flex: 1;
  min-width: 144px;
}
.scope-tools strong,
.scope-tools span {
  margin-right: auto;
}
.push {
  margin-left: auto;
}
</style>
