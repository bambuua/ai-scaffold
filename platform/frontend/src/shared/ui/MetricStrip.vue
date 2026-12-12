<script setup lang="ts">
export interface MetricItem {
  label: string
  value: string | number
  hint?: string
  tone?: 'default' | 'brand' | 'success' | 'warning' | 'danger'
}

defineProps<{ items: MetricItem[] }>()
</script>

<template>
  <section class="metric-strip" aria-label="关键指标概览">
    <article
      v-for="item in items"
      :key="item.label"
      class="metric-card"
      :class="item.tone ? `tone-${item.tone}` : 'tone-default'"
    >
      <div class="metric-label">{{ item.label }}</div>
      <div class="metric-value">{{ item.value }}</div>
      <div v-if="item.hint" class="metric-hint">{{ item.hint }}</div>
    </article>
  </section>
</template>

<style scoped>
.metric-strip {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(170px, 1fr));
  gap: 12px;
  margin-block-end: var(--workbench-section-gap);
}
.metric-card {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 14px 16px;
  background: var(--workbench-surface);
  border: 1px solid var(--border);
  border-radius: var(--workbench-radius);
  box-shadow: var(--shadow-xs);
  min-width: 0;
  transition: border-color 0.16s ease, box-shadow 0.16s ease;
}
.metric-card:hover {
  border-color: color-mix(in srgb, var(--primary) 35%, var(--border));
  box-shadow: var(--shadow-card);
}
.metric-label {
  font-size: var(--ui-caption-size);
  line-height: var(--ui-caption-line);
  font-weight: 500;
  color: var(--muted);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.metric-value {
  font-size: 22px;
  line-height: 28px;
  font-weight: 700;
  letter-spacing: -0.02em;
  color: var(--text);
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.metric-card.tone-brand .metric-value {
  color: var(--primary);
}
.metric-card.tone-success .metric-value {
  color: var(--badge-success-text);
}
.metric-card.tone-warning .metric-value {
  color: var(--badge-warning-text);
}
.metric-card.tone-danger .metric-value {
  color: var(--badge-danger-text);
}
.metric-hint {
  font-size: 12px;
  line-height: 16px;
  color: var(--placeholder);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
@media (max-width: 767px) {
  .metric-strip {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 8px;
  }
  .metric-card {
    padding: 12px;
  }
  .metric-value {
    font-size: 18px;
    line-height: 24px;
  }
}
</style>
