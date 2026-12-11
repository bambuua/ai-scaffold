<script setup lang="ts">
defineProps<{ title: string; compactActions?: boolean }>()
</script>

<template>
  <header class="page-title-bar">
    <h1 :title="title">{{ title }}</h1>
    <div v-if="$slots.actions" class="page-title-actions" :class="{ 'can-collapse': compactActions }">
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
  gap: var(--workbench-gap);
  block-size: var(--ui-page-header-height);
  min-inline-size: 0;
  margin-block: 0 var(--workbench-section-gap);
  background: var(--canvas);
  container: page-title / inline-size;
}
.page-title-bar > h1 {
  min-inline-size: 0;
  margin: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: var(--ui-page-title-size);
  line-height: var(--ui-page-title-line);
  font-weight: 700;
}
.page-title-actions, .page-title-popover {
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
  .page-title-actions.can-collapse { display: none; }
  .page-title-compact { display: block; }
}
@media (min-width: 1024px) and (min-height: 680px) {
  .page-title-bar {
    position: sticky;
    inset-block-start: 0;
    z-index: 2;
  }
}
</style>
