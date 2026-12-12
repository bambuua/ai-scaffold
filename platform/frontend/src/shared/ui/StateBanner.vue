<script setup lang="ts">
defineProps<{
  message: string
  type?: 'error' | 'warning' | 'info'
  retryLabel?: string
  showRetry?: boolean
}>()

const emit = defineEmits<{ retry: [] }>()
</script>

<template>
  <div v-if="message" class="state-banner" :class="`is-${type || 'error'}`" role="alert">
    <span class="state-banner-text">{{ message }}</span>
    <el-button v-if="showRetry" size="small" @click="emit('retry')">
      {{ retryLabel || '重试' }}
    </el-button>
  </div>
</template>

<style scoped>
.state-banner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 14px;
  margin-block-end: 12px;
  border-radius: var(--ui-control-radius);
  font-size: 13px;
  line-height: 20px;
}
.state-banner.is-error {
  background: var(--badge-danger-bg);
  color: var(--badge-danger-text);
  border: 1px solid var(--badge-danger-border);
}
.state-banner.is-warning {
  background: var(--badge-warning-bg);
  color: var(--badge-warning-text);
  border: 1px solid var(--badge-warning-border);
}
.state-banner.is-info {
  background: var(--badge-brand-bg);
  color: var(--badge-brand-text);
  border: 1px solid var(--badge-brand-border);
}
.state-banner-text {
  min-width: 0;
  overflow-wrap: anywhere;
}
</style>
