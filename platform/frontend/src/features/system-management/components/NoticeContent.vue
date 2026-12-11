<script setup lang="ts">
import type { NoticeContent } from '../api/system'
import { computed } from 'vue'
import { noticeImageSources } from './notice-image-sources'
const props = defineProps<{ content: NoticeContent; imageBase?: string }>()
const html = computed(() =>
  noticeImageSources(
    props.content.bodyHtml || '',
    props.imageBase ? (id) => props.imageBase + id : undefined,
  ),
)
</script>

<template>
  <!-- 富文本仅渲染详情接口返回的服务端清洗产物。 -->
  <!-- eslint-disable-next-line vue/no-v-html -->
  <div
    v-if="content.bodyFormat === 'RICH_HTML' && content.bodyHtml"
    class="notice-format"
    v-html="html"
  />
  <div v-else class="notice-format notice-plain">{{ content.body }}</div>
</template>

<style>
.notice-format {
  color: var(--text);
  line-height: 1.75;
  overflow-wrap: anywhere;
}
.notice-plain {
  white-space: pre-wrap;
}
.notice-format :is(p, ul, ol, blockquote, h2, h3) {
  margin-block: 0 0.65em;
}
.notice-format :is(p, ul, ol, blockquote):last-child {
  margin-block-end: 0;
}
.notice-format blockquote {
  margin-inline: 0;
  padding-inline-start: 12px;
  border-inline-start: 3px solid var(--el-color-primary);
}
.notice-format a {
  color: var(--el-color-primary);
  text-decoration: underline;
}
.notice-format img {
  display: block;
  max-width: 100%;
  height: auto;
  margin: 8px 0;
}
</style>
