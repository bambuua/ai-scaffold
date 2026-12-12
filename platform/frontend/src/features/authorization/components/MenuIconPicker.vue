<script setup lang="ts">
import { computed } from 'vue'
import { menuIconGroups, menuIconMap } from '../menu-icons'

const props = withDefaults(
  defineProps<{
    modelValue: string | null
    placeholder?: string
    clearable?: boolean
  }>(),
  {
    placeholder: '搜索或选择菜单图标',
    clearable: true,
  },
)

const emit = defineEmits<{ 'update:modelValue': [value: string | null] }>()

const activeIcon = computed(() => (props.modelValue ? menuIconMap[props.modelValue] : undefined))
</script>

<template>
  <el-select
    :model-value="modelValue || undefined"
    :clearable="clearable"
    filterable
    :placeholder="placeholder"
    class="menu-icon-picker"
    @update:model-value="(val: string | undefined) => emit('update:modelValue', val || null)"
  >
    <template v-if="activeIcon" #prefix>
      <el-icon class="picker-prefix-icon"><component :is="activeIcon" /></el-icon>
    </template>
    <el-option-group v-for="group in menuIconGroups" :key="group.label" :label="group.label">
      <el-option
        v-for="item in group.options"
        :key="item.key"
        :value="item.key"
        :label="`${item.label} (${item.key})`"
      >
        <div class="icon-option-row">
          <span class="icon-option-left">
            <el-icon class="icon-option-glyph"><component :is="item.component" /></el-icon>
            <span class="icon-option-label">{{ item.label }}</span>
          </span>
          <code class="code-pill icon-option-key">{{ item.key }}</code>
        </div>
      </el-option>
    </el-option-group>
  </el-select>
</template>

<style scoped>
.menu-icon-picker {
  width: 100%;
}
.picker-prefix-icon {
  color: var(--primary);
  font-size: 15px;
}
.icon-option-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  width: 100%;
}
.icon-option-left {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}
.icon-option-glyph {
  font-size: 15px;
  color: var(--muted);
  flex: none;
}
.icon-option-label {
  font-size: 13px;
  color: var(--text);
}
.icon-option-key {
  font-size: 11px;
  flex: none;
}
</style>
