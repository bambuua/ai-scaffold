<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { readApiBindings, saveApiBindings } from '../resource-api'
import type { ApiBindings } from '../resource-api'
import Reauthentication from '../../security/components/Reauthentication.vue'
const props = defineProps<{ nodeId: string }>()
const emit = defineEmits<{ changed: [] }>()
const data = ref<ApiBindings>(),
  selected = ref<string[]>([]),
  keyword = ref(''),
  reason = ref('')
const error = ref(''),
  busy = ref(false),
  confirming = ref(false)
const rows = computed(
  () =>
    data.value?.apis.filter(
      (a) =>
        !keyword.value ||
        (a.name + a.path + a.method).toLowerCase().includes(keyword.value.toLowerCase()),
    ) || [],
)
async function load() {
  try {
    data.value = await readApiBindings(props.nodeId)
    selected.value = [...data.value.apiIds]
  } catch (e) {
    error.value = e instanceof Error ? e.message : '接口读取失败'
  }
}
/** 完整集合保存；关键词筛选不会删除筛选以外的关联。 */
async function save() {
  if (!data.value || reason.value.trim().length < 2) {
    error.value = '请填写2—200字关联原因'
    return
  }
  busy.value = true
  try {
    await saveApiBindings(props.nodeId, data.value.menuRevision, {
      apiIds: selected.value,
      reason: reason.value.trim(),
    })
    ElMessage.success('关联已保存，已有角色授权保持不变')
    confirming.value = false
    await load()
    emit('changed')
  } catch (e) {
    error.value = e instanceof Error ? e.message : '保存失败，草稿已保留'
  } finally {
    busy.value = false
  }
}
onMounted(load)
</script>
<template>
  <section>
    <el-alert
      title="这里维护建议关联。角色可选择复制这些接口，也可以单独授权；修改关联不会改变任何已有角色。"
      type="info"
      :closable="false"
    />
    <el-input
      v-model="keyword"
      clearable
      class="filter-keyword"
      placeholder="按接口用途、请求方法或路径筛选"
      aria-label="筛选关联接口"
    />
    <p>已关联 {{ selected.length }} 个接口</p>
    <el-checkbox-group v-model="selected" class="api-binding-list">
      <el-checkbox v-for="a in rows" :key="a.id" :value="a.id" :disabled="!a.enabled">
        <span>{{ a.name }}</span><code>{{ a.method }} {{ a.path }}</code>
      </el-checkbox>
    </el-checkbox-group>
    <el-form label-position="top"
      ><el-form-item label="关联原因" required>
        <el-input
          v-model="reason"
          placeholder="请填写2—200字关联原因"
          :maxlength="200"
          show-word-limit
        /> </el-form-item
    ></el-form>
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <el-button type="primary" @click="confirming = true" :disabled="!data">保存关联</el-button>
    <Reauthentication v-if="confirming" @confirmed="save" @close="confirming = false" />
  </section>
</template>
<style scoped>
.api-binding-list {
  display: flex;
  flex-direction: column;
  max-height: 55vh;
  overflow: auto;
  margin: 16px 0;
}
.api-binding-list :deep(.el-checkbox) {
  min-height: 52px;
  height: auto;
  margin: 0;
  padding: 8px;
  border-bottom: 1px solid #e5e7eb;
}
code {
  display: block;
  color: #64748b;
  font-size: 12px;
}
</style>
