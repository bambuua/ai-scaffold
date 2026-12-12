<script setup lang="ts">
/* global AbortController, HTMLElement, KeyboardEvent, PointerEvent */
import { computed, onMounted, onUnmounted, provide, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import {
  Bell,
  Close,
  FullScreen,
  Menu,
  Moon,
  Search,
  Sunny,
  SwitchButton,
  Tickets,
} from '@element-plus/icons-vue'
import type { NavNode } from '../../features/authorization/types'
import { noticeList, type Notice } from '../../features/system-management/api/system'
import { displayTime } from '../../shared/time'
import MenuNavigation from '../../features/authorization/components/MenuNavigation.vue'
import {
  inspectorKey,
  type InspectorLog,
  type InspectorSelection,
} from '../../shared/ui/workbench-inspector'

const props = defineProps<{
  nodes: NavNode[]
  section: string
  label: string
  name: string
  logo: string
  username: string
  unread: number | null
}>()
const emit = defineEmits<{ logout: []; refreshUnread: []; brandUnavailable: [] }>()
const router = useRouter()
const compact = ref(false)
const mobileNav = ref(false)
const mobile = ref(window.matchMedia('(max-width: 767px)').matches)
const groups = ref<{ expand: boolean }>()
const layoutHelp = ref(false)
const host = window.location.host
const theme = ref(window.localStorage.getItem('platform.theme') === 'dark')
const commandsOpen = ref(false)
const commandInput = ref<{ focus: () => void }>()
const keyword = ref('')
const selection = ref<InspectorSelection>()
const inspectorOpen = ref(false)
const maximized = ref(false)
const width = ref(410)
const inspectorTab = ref('properties')
const logs = ref<InspectorLog[]>([])
const logsError = ref('')
const logsBusy = ref(false)
const outcomes: Record<string, string> = { SUCCESS: '成功', REJECTED: '拒绝', FAILED: '失败' }
const notices = ref<Notice[]>([])
const noticeError = ref('')
const noticeBusy = ref(false)
const unreadOnly = ref(false)
let notificationRequest = 0
let drag: AbortController | undefined

provide(inspectorKey, (value) => {
  selection.value = value
  inspectorOpen.value = true
  inspectorTab.value = 'properties'
})

/** 搜索与侧栏共用授权目录，个人页面来自已登录用户的固定入口。 */
function flatten(nodes: NavNode[]): { label: string; path: string }[] {
  return nodes.flatMap((node) =>
    node.path
      ? [{ label: node.name, path: '/' + node.path.replace(/^#\/?/, '') }]
      : flatten(node.children),
  )
}
const personal = [
  { label: '个人账户', path: '/account' },
  { label: '站内通知', path: '/personal-notices' },
  { label: '我的文件', path: '/personal-files' },
]
const commands = computed(() =>
  [...flatten(props.nodes), ...personal].filter(({ label, path }) =>
    (label + ' ' + path).toLowerCase().includes(keyword.value.trim().toLowerCase()),
  ),
)
/** 仅在查看日志时通过业务页提供的授权入口查询。 */
async function loadInspectorLogs() {
  const current = selection.value
  logs.value = []
  logsError.value = ''
  if (inspectorTab.value !== 'logs' || !current?.logs) {
    logsBusy.value = false
    return
  }
  logsBusy.value = true
  try {
    const result = await current.logs()
    if (current === selection.value) logs.value = result
  } catch (error) {
    if (current === selection.value) logsError.value = (error as Error).message
  } finally {
    if (current === selection.value) logsBusy.value = false
  }
}
watch([selection, inspectorTab], loadInspectorLogs)
const activeCommand = ref(0)
const breadcrumbGroup = computed(
  () =>
    props.nodes.find((node) => flatten([node]).some(({ path }) => path === '/' + props.section))
      ?.name || '个人中心',
)
watch(keyword, () => {
  activeCommand.value = 0
})
watch(
  () => props.section,
  () => {
    mobileNav.value = false
    selection.value = undefined
    inspectorOpen.value = false
    maximized.value = false
    inspectorTab.value = 'properties'
  },
)
watch(
  theme,
  (dark) => {
    document.documentElement.classList.toggle('dark', dark)
    window.localStorage.setItem('platform.theme', dark ? 'dark' : 'light')
  },
  { immediate: true },
)

function updateViewport() {
  mobile.value = window.matchMedia('(max-width: 767px)').matches
  if (!mobile.value) mobileNav.value = false
}
function toggleNavigation() {
  if (mobile.value) mobileNav.value = !mobileNav.value
  else compact.value = !compact.value
}
function closeInspector() {
  inspectorOpen.value = false
  maximized.value = false
}
function toggleInspector() {
  if (inspectorOpen.value) closeInspector()
  else inspectorOpen.value = true
}
function openCommands() {
  keyword.value = ''
  activeCommand.value = 0
  commandsOpen.value = true
}
function openNotifications() {
  void loadNotices()
  emit('refreshUnread')
}
function go(path?: string) {
  if (!path) return
  commandsOpen.value = false
  void router.push(path)
}
function moveCommand(delta: number) {
  if (!commands.value.length) return
  activeCommand.value =
    (activeCommand.value + delta + commands.value.length) % commands.value.length
  document
    .getElementById('workbench-command-' + activeCommand.value)
    ?.scrollIntoView({ block: 'nearest' })
}
function shortcuts(event: KeyboardEvent) {
  if (!(event.metaKey || event.ctrlKey)) return
  if (event.key.toLowerCase() === 'k') {
    event.preventDefault()
    openCommands()
  } else if (
    event.key.toLowerCase() === 'b' &&
    !(
      event.target instanceof HTMLElement &&
      event.target.closest('input,textarea,[contenteditable=true]')
    )
  ) {
    event.preventDefault()
    toggleNavigation()
  }
}

/** 通知面板只读取当前会话可见通知，点击后进入个人收件箱。 */
async function loadNotices() {
  const version = ++notificationRequest
  noticeBusy.value = true
  noticeError.value = ''
  try {
    const page = await noticeList(false, 1, String(unreadOnly.value))
    if (version === notificationRequest) notices.value = page.records
  } catch (error) {
    if (version === notificationRequest) noticeError.value = (error as Error).message
  } finally {
    if (version === notificationRequest) noticeBusy.value = false
  }
}
watch(unreadOnly, loadNotices)

function resize(event: PointerEvent) {
  if (event.button !== 0 || maximized.value || !window.matchMedia('(min-width: 1024px)').matches)
    return
  event.preventDefault()
  drag?.abort()
  drag = new AbortController()
  const start = event.clientX
  const previous = width.value
  const options = { signal: drag.signal }
  window.addEventListener(
    'pointermove',
    (move) => {
      width.value = Math.max(280, Math.min(640, previous + start - move.clientX))
    },
    options,
  )
  window.addEventListener('pointerup', () => drag?.abort(), options)
  window.addEventListener('pointercancel', () => drag?.abort(), options)
}

onMounted(() => {
  window.addEventListener('keydown', shortcuts)
  window.addEventListener('resize', updateViewport)
})
onUnmounted(() => {
  drag?.abort()
  notificationRequest++
  window.removeEventListener('keydown', shortcuts)
  window.removeEventListener('resize', updateViewport)
  document.documentElement.classList.remove('dark')
})
</script>

<template>
  <div
    class="app-shell reference-shell"
    :class="{ 'nav-compact': compact, 'mobile-nav-open': mobileNav }"
    :style="{ '--inspector-track': inspectorOpen ? width + 'px' : '0px' }"
  >
    <header class="topbar reference-topbar">
      <div class="reference-brand">
        <button
          class="shell-icon"
          type="button"
          aria-label="展开或收起导航"
          :aria-expanded="mobile ? mobileNav : !compact"
          @click="toggleNavigation"
        >
          <el-icon><Menu /></el-icon>
        </button>
        <span class="brand-symbol"
          ><img v-if="logo" :src="logo" alt="" @error="emit('brandUnavailable')" /><template v-else
            >A</template
          ></span
        >
        <strong>{{ name }}</strong>
        <el-popover placement="bottom-start" trigger="click" :width="240">
          <template #reference>
            <button class="environment-trigger" type="button" aria-label="查看当前部署">
              <span aria-hidden="true" /> 当前部署
            </button>
          </template>
          <strong>当前部署</strong>
          <p>{{ host }}</p>
        </el-popover>
        <span class="reference-breadcrumb"
          >{{ breadcrumbGroup }} / <b>{{ label }}</b></span
        >
      </div>
      <button class="reference-search" type="button" @click="openCommands">
        <el-icon><Search /></el-icon> <span>检索模块、页面或操作入口</span> <kbd>Ctrl K</kbd>
      </button>
      <div class="reference-actions">
        <button
          class="shell-icon mobile-search"
          type="button"
          aria-label="查找页面"
          @click="openCommands"
        >
          <el-icon><Search /></el-icon>
        </button>
        <el-popover trigger="click" placement="bottom-end" :width="340" @show="openNotifications">
          <template #reference>
            <button
              class="shell-icon"
              type="button"
              title="站内消息"
              :aria-label="unread ? '站内消息，' + unread + ' 条未读' : '站内消息'"
            >
              <el-badge class="shell-icon-badge" :value="unread || 0" :max="99" :hidden="!unread"
                ><el-icon><Bell /></el-icon
              ></el-badge>
            </button>
          </template>
          <div class="reference-notice-head">
            <strong>站内消息</strong
            ><el-switch v-model="unreadOnly" aria-label="仅看未读" active-text="仅看未读" />
          </div>
          <div class="reference-notice-list" v-loading="noticeBusy">
            <el-alert v-if="noticeError" :title="noticeError" type="error" :closable="false" />
            <p v-else-if="!noticeBusy && !notices.length">暂无通知</p>
            <RouterLink
              v-for="notice in notices"
              :key="notice.id"
              :to="{ path: '/personal-notices', query: { notice: notice.id } }"
            >
              <span>{{ notice.title }}</span><small
                >{{ notice.read ? '已读' : '未读' }} · {{ displayTime(notice.publishedAt) }}</small
              >
            </RouterLink>
          </div>
          <RouterLink to="/personal-notices">查看全部通知</RouterLink>
        </el-popover>
        <button
          class="shell-icon"
          type="button"
          :aria-label="theme ? '切换浅色主题' : '切换深色主题'"
          @click="theme = !theme"
        >
          <el-icon><Sunny v-if="theme" /><Moon v-else /></el-icon>
        </button>
        <button
          class="shell-icon"
          type="button"
          aria-label="切换检查器"
          :aria-expanded="inspectorOpen"
          @click="toggleInspector"
        >
          <el-icon><Tickets /></el-icon>
        </button>
        <el-dropdown trigger="click">
          <button class="shell-account" type="button" aria-label="账户菜单">
            <span class="avatar">{{ username.slice(0, 1).toUpperCase() }}</span><span>{{
              username
            }}</span>
          </button>
          <template #dropdown
            ><el-dropdown-menu>
              <el-dropdown-item
                v-for="entry in personal"
                :key="entry.path"
                @click="go(entry.path)"
                >{{ entry.label }}</el-dropdown-item
              >
              <el-dropdown-item divided :icon="SwitchButton" @click="emit('logout')"
                >退出</el-dropdown-item
              >
            </el-dropdown-menu></template
          >
        </el-dropdown>
      </div>
    </header>
    <button
      v-if="mobileNav"
      class="mobile-navigation-mask"
      aria-label="关闭导航"
      type="button"
      @click="mobileNav = false"
    />
    <aside class="sidebar reference-sidebar">
      <div v-if="!compact || mobileNav" class="sidebar-tools">
        <span>功能导航</span>
        <el-button text size="small" @click="groups = { expand: !groups?.expand }">
          {{ groups?.expand ? '全部收起' : '全部展开' }}
        </el-button>
      </div>
      <nav class="sidebar-navigation" aria-label="功能导航">
        <MenuNavigation
          :nodes="nodes"
          :section="section"
          :compact="compact && !mobileNav"
          :group-command="groups"
        />
        <RouterLink
          v-for="entry in personal"
          :key="entry.path"
          class="nav-item"
          :class="{ active: '/' + section === entry.path }"
          :to="entry.path"
          :title="entry.label"
        >
          <el-icon aria-hidden="true"><Tickets /></el-icon><span>{{ entry.label }}</span>
        </RouterLink>
      </nav>
      <button
        class="nav-item layout-help"
        type="button"
        aria-label="工作台布局与快捷键"
        @click="layoutHelp = true"
      >
        <el-icon aria-hidden="true"><Tickets /></el-icon><span>工作台布局与快捷键</span>
      </button>
    </aside>
    <main class="workspace-content reference-content"><slot /></main>
    <aside
      v-if="inspectorOpen"
      class="reference-inspector"
      :class="{ maximized }"
      :style="{ '--inspector-width': width + 'px' }"
      aria-label="对象检查器"
    >
      <div
        v-if="!maximized"
        class="inspector-resize"
        role="separator"
        aria-label="检查器宽度"
        aria-orientation="vertical"
        tabindex="0"
        @pointerdown="resize"
        @keydown.left.prevent="width = Math.min(640, width + 16)"
        @keydown.right.prevent="width = Math.max(280, width - 16)"
      />
      <div class="inspector-heading">
        <div>
          <small>{{ selection?.type || '上下文检查器' }}</small><strong v-if="selection">{{
            selection.title
          }}</strong>
        </div>
        <button
          class="shell-icon"
          type="button"
          :aria-label="maximized ? '还原检查器' : '最大化检查器'"
          @click="maximized = !maximized"
        >
          <el-icon><FullScreen /></el-icon>
        </button>
        <button class="shell-icon" type="button" aria-label="关闭检查器" @click="closeInspector">
          <el-icon><Close /></el-icon>
        </button>
      </div>
      <template v-if="selection">
        <dl v-if="!selection.logs" class="inspector-fields inspector-properties">
          <template v-for="(value, key) in selection.fields" :key="key">
            <dt>{{ key }}</dt>
            <dd>{{ value ?? '—' }}</dd>
          </template>
        </dl>
        <el-tabs v-else v-model="inspectorTab" class="inspector-tabs">
          <el-tab-pane label="属性" name="properties">
            <dl class="inspector-fields">
              <template v-for="(value, key) in selection.fields" :key="key"
                ><dt>{{ key }}</dt>
                <dd>{{ value ?? '—' }}</dd></template
              >
            </dl>
          </el-tab-pane>
          <el-tab-pane label="操作日志" name="logs">
            <el-alert v-if="logsError" type="error" :title="logsError" :closable="false" />
            <el-button v-if="logsError" text @click="loadInspectorLogs">重试</el-button>
            <ul v-else v-loading="logsBusy" class="inspector-logs">
              <li v-for="entry in logs" :key="entry.id">
                {{ displayTime(entry.occurredAt) }} · {{ entry.action }} ·
                {{ outcomes[entry.result] || entry.result }}
              </li>
              <li v-if="!logsBusy && !logs.length">暂无操作日志</li>
            </ul>
          </el-tab-pane>
        </el-tabs>
        <div class="inspector-actions">
          <el-button v-if="selection.details" @click="selection.details()">查看详情</el-button
          ><el-button v-if="selection.edit" type="primary" @click="selection.edit()"
            >编辑</el-button
          >
        </div>
      </template>
      <el-empty v-else description="选择一条记录查看属性" :image-size="60" />
    </aside>
    <el-dialog
      v-model="commandsOpen"
      title="全局命令"
      width="min(600px, 94vw)"
      align-center
      append-to-body
      @opened="commandInput?.focus()"
    >
      <el-input
        ref="commandInput"
        v-model="keyword"
        aria-label="检索功能"
        placeholder="输入页面名称"
        @keydown.down.prevent="moveCommand(1)"
        @keydown.up.prevent="moveCommand(-1)"
        @keydown.enter.prevent="go(commands[activeCommand]?.path)"
      />
      <div class="reference-command-list">
        <button
          v-for="(entry, index) in commands"
          :id="'workbench-command-' + index"
          :key="entry.path"
          type="button"
          :class="{ active: activeCommand === index }"
          @click="go(entry.path)"
        >
          {{ entry.label }}
        </button>
        <el-empty v-if="!commands.length" :image-size="45" description="没有匹配的页面" />
      </div>
    </el-dialog>
    <el-dialog
      v-model="layoutHelp"
      title="工作台布局与快捷键"
      width="min(550px, 94vw)"
      align-center
      append-to-body
    >
      <el-descriptions :column="1" border>
        <el-descriptions-item label="功能导航"
          >按模块折叠；使用 Ctrl／⌘ + B 切换导航。</el-descriptions-item
        >
        <el-descriptions-item label="全局命令"
          >使用 Ctrl／⌘ + K 查找可访问的页面。</el-descriptions-item
        >
        <el-descriptions-item label="对象检查器"
          >选择记录后查看属性，可拖动边界改变宽度或最大化。</el-descriptions-item
        >
      </el-descriptions>
    </el-dialog>
  </div>
</template>
