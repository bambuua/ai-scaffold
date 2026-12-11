<script setup lang="ts">
import type { NavNode } from '../types'
import { reactive, watch } from 'vue'
import { RouterLink } from 'vue-router'
import type { Component } from 'vue'
import {
  User,
  OfficeBuilding,
  Menu,
  Setting,
  Lock,
  Monitor,
  Folder,
  Grid,
} from '@element-plus/icons-vue'
const icons: Record<string, Component> = {
  User,
  OfficeBuilding,
  Menu,
  Setting,
  Lock,
  Monitor,
  Folder,
}
const props = defineProps<{
  nodes: NavNode[]
  section: string
  compact?: boolean
  groupCommand?: { expand: boolean }
}>()
const expanded = reactive(new Set<string>())
function contains(node: NavNode, path: string): boolean {
  return node.path === path || node.children.some((child) => contains(child, path))
}
watch(
  () => [props.section, props.nodes] as const,
  ([section, nodes], previous) => {
    for (const node of nodes) {
      if (
        !node.path &&
        contains(node, '#' + section) &&
        (previous?.[0] !== section || !previous[1].some((old) => old.id === node.id))
      ) {
        expanded.add(node.id)
      }
    }
  },
  { immediate: true },
)
function toggle(id: string) {
  if (expanded.has(id)) expanded.delete(id)
  else expanded.add(id)
}
watch(
  () => props.groupCommand,
  (command) => {
    if (!command) return
    for (const node of props.nodes) {
      if (node.path) continue
      if (command.expand) expanded.add(node.id)
      else expanded.delete(node.id)
    }
  },
)
</script>
<template>
  <template v-for="node in nodes" :key="node.id">
    <RouterLink
      v-if="node.path"
      :aria-current="section === node.path.slice(1) ? 'page' : undefined"
      :title="node.name"
      :aria-label="node.name"
      :to="'/' + node.path.replace(/^#\/?/, '')"
      :class="['nav-item', { active: section === node.path?.slice(1) }]"
      ><el-icon aria-hidden="true"
        ><component :is="(node.iconKey && icons[node.iconKey]) || Grid" /></el-icon
      ><span v-if="!compact">{{ node.name }}</span></RouterLink
    >
    <div v-else class="nav-group">
      <button
        v-if="!compact"
        class="nav-group-toggle"
        type="button"
        :aria-expanded="expanded.has(node.id)"
        :aria-controls="'menu-group-' + node.id"
        @click="toggle(node.id)"
      >
        {{ node.name }}
      </button>
      <div
        v-show="compact || expanded.has(node.id)"
        :id="'menu-group-' + node.id"
        class="nav-children"
      >
        <MenuNavigation
          :nodes="node.children"
          :section="section"
          :compact="compact"
          :group-command="groupCommand"
        />
      </div>
    </div>
  </template>
</template>
