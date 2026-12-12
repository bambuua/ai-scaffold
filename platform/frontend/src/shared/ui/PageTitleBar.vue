<script setup lang="ts">
defineProps<{ title: string; subtitle?: string; compactActions?: boolean }>()
</script>

<template>
  <header class="page-title-bar">
    <div class="page-title-heading">
      <h1 :title="title">{{ title }}</h1>
      <p v-if="subtitle" class="page-title-subtitle">{{ subtitle }}</p>
    </div>
    <div
      v-if="$slots.actions"
      class="page-title-actions"
      :class="{ 'can-collapse': compactActions }"
    >
      <slot name="actions" />
    </div>
    <div v-if="$slots.actions && compactActions" class="page-title-compact">
      <el-popover trigger="click" placement="bottom-end" :width="218">
        <template #reference><el-button>页面操作</el-button></template>
        <div class="page-title-popover"><slot name="actions" /></div>
      </el-popover>
    </div>
  </header>
</template>

<style scoped>
.page-title-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  min-block-size: var(--ui-page-header-height);
  min-inline-size: 0;
  margin-block: 0 var(--workbench-section-gap);
  padding-block: 6px;
  background: var(--canvas);
  border-block-end: 1px solid var(--weak-border);
  container: page-title / inline-size;
}
.page-title-heading {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-inline-size: 0;
}
.page-title-heading > h1 {
  min-inline-size: 0;
  margin: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: var(--ui-page-title-size);
  line-height: var(--ui-page-title-line);
  font-weight: 700;
  letter-spacing: -0.025em;
  color: var(--text);
}
.page-title-subtitle {
  margin: 0;
  font-size: var(--ui-caption-size);
  line-height: var(--ui-caption-line);
  color: var(--muted);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.page-title-actions,
.page-title-popover {
  display: flex;
  align-items: center;
  flex: none;
  gap: var(--workbench-gap);
}
.page-title-compact {
  display: none;
  flex: none;
}
.page-title-popover {
  flex-direction: column;
  align-items: stretch;
}
.page-title-actions :deep(.el-button + .el-button),
.page-title-popover :deep(.el-button + .el-button) {
  margin-inline-start: 0;
}
@container page-title (max-width: 700px) {
  .page-title-actions.can-collapse {
    display: none;
  }
  .page-title-compact {
    display: block;
  }
}
@media (min-width: 1024px) and (min-height: 680px) {
  .page-title-bar {
    position: sticky;
    inset-block-start: 0;
    z-index: 2;
  }
}
</style>
