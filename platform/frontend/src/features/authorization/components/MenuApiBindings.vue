<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { readApiBindings, saveApiBindings } from '../resource-api'
import type { ApiBindings } from '../resource-api'
import Reauthentication from '../../security/components/Reauthentication.vue'
import StateBanner from '../../../shared/ui/StateBanner.vue'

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
function methodClass(method: string) {
  return `is-${method.toLowerCase()}`
}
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
  <section class="api-bindings-panel">
    <StateBanner
      type="info"
      message="这里维护建议关联。角色可选择复制这些接口，也可以单独授权；修改关联不会改变任何已有角色。"
    />
    <div class="binding-toolbar">
      <el-input
        v-model="keyword"
        clearable
        class="filter-keyword"
        placeholder="按接口用途、请求方法或路径筛选"
        aria-label="筛选关联接口"
      />
      <el-tag size="small" type="primary" effect="plain">
        已关联 {{ selected.length }} 个接口
      </el-tag>
    </div>
    <el-checkbox-group v-model="selected" class="api-binding-list">
      <el-checkbox v-for="a in rows" :key="a.id" :value="a.id" :disabled="!a.enabled">
        <div class="binding-item">
          <span class="binding-name">{{ a.name }}</span>
          <div class="binding-endpoint">
            <span class="http-method" :class="methodClass(a.method)">{{ a.method }}</span>
            <code class="code-pill">{{ a.path }}</code>
          </div>
        </div>
      </el-checkbox>
    </el-checkbox-group>
    <el-form label-position="top">
      <el-form-item label="关联原因" required>
        <el-input
          v-model="reason"
          placeholder="请填写2—200字关联原因"
          :maxlength="200"
          show-word-limit
        />
      </el-form-item>
    </el-form>
    <StateBanner :message="error" />
    <div class="binding-actions">
      <el-button type="primary" :loading="busy" :disabled="!data" @click="confirming = true">
        保存关联
      </el-button>
    </div>
    <Reauthentication v-if="confirming" @confirmed="save" @close="confirming = false" />
  </section>
</template>
<style scoped>
.api-bindings-panel {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.binding-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}
.api-binding-list {
  display: flex;
  flex-direction: column;
  max-height: 50vh;
  overflow: auto;
  border: 1px solid var(--border);
  border-radius: var(--workbench-radius);
  background: var(--workbench-surface);
  padding: 4px 10px;
}
.api-binding-list :deep(.el-checkbox) {
  min-height: 52px;
  height: auto;
  margin: 0;
  padding: 8px 4px;
  border-bottom: 1px solid var(--weak-border);
  align-items: flex-start;
}
.api-binding-list :deep(.el-checkbox:last-child) {
  border-bottom: 0;
}
.api-binding-list :deep(.el-checkbox__label) {
  min-width: 0;
  flex: 1;
}
.binding-item {
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.binding-name {
  font-size: 13px;
  font-weight: 500;
  color: var(--text);
}
.binding-endpoint {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
}
.binding-actions {
  display: flex;
  justify-content: flex-end;
}
</style>
