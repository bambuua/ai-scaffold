<script setup lang="ts">
import { ref } from 'vue'
import { request } from '../../../shared/http/client'
const props = defineProps<{ userId: string }>()
/** 仅角色操作的结果，仍需账户与资源实例条件，不是登录凭证。 */
interface OperationSource {
  /** 中文业务操作。 */ name: string
  /** 稳定代码。 */ code: string
  /** 角色及当前范围条件是否就绪。 */ ready: boolean
  /** 其他执行限制。 */ reason: string
  /** 有效授予角色。 */ sources: {
    roleCode: string
    roleName: string
    sourceType: string
    orgId?: string
    orgName?: string
    coverage?: string
  }[]
}
const open = ref(false),
  busy = ref(false),
  error = ref(''),
  rows = ref<OperationSource[]>([])
function sourceLabel(source: OperationSource['sources'][number]) {
  if (source.sourceType === 'DIRECT') return source.roleName + '（直接授予）'
  const kind = source.sourceType === 'DEPARTMENT' ? '部门' : '机构'
  return `${source.roleName}（${kind}：${source.orgName || source.orgId}，${source.coverage === 'SUBTREE' ? '包含下级' : '仅本级'}）`
}
async function load() {
  open.value = true
  busy.value = true
  error.value = ''
  try {
    rows.value = (
      await request<{ items: OperationSource[] }>(
        `/api/v1/users/${props.userId}/effective-permissions`,
      )
    ).items
  } catch (e) {
    error.value = e instanceof Error ? e.message : '操作来源读取失败'
  } finally {
    busy.value = false
  }
}
</script>
<template>
  <el-button text type="primary" @click="load">查看角色操作合并结果</el-button
  ><el-dialog v-model="open" title="角色操作合并结果与来源" append-to-body width="min(960px,95vw)"
    ><el-alert
      title="此处合并启用角色的明确操作。执行仍需有效账号、近期认证及资源实例授权；从一个角色撤销不影响其他角色的授予。"
      type="info"
      :closable="false" /><el-alert
      v-if="error"
      :title="error"
      type="error"
      :closable="false"
      role="alert" /><el-button v-if="error" @click="load">重试读取</el-button
    ><el-table v-loading="busy" :data="rows" row-key="code" empty-text="当前没有有效角色授予操作"
      ><el-table-column prop="name" label="业务操作" min-width="140" /><el-table-column
        label="来源角色"
        min-width="180"
        ><template #default="{ row }">{{
          row.sources.map(sourceLabel).join('、')
        }}</template></el-table-column
      ><el-table-column label="角色判定" min-width="130"
        ><template #default="{ row }">{{
          row.ready ? '操作已授予' : '当前未就绪'
        }}</template></el-table-column
      ><el-table-column prop="reason" label="执行限制" min-width="260" /></el-table
  ></el-dialog>
</template>
