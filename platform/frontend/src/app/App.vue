<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, defineAsyncComponent, watch } from 'vue'
import { RouterView, useRoute } from 'vue-router'
import WorkbenchShell from './layouts/WorkbenchShell.vue'
import { request } from '../shared/http/client'
import { brandImageUrl, loadBrandImages, type BrandImage } from '../shared/http/branding'
import {
  access,
  clearAccess,
  navigation,
  refreshAccess,
} from '../features/authorization/composables/useAccess'
import pages from '../../../catalog/pages.generated.json'
import { routePages } from './pageRegistry'
import { initialSetupToken } from './router'

import type { Navigation, NavNode } from '../features/authorization/types'
const navigationError = ref('')
/** 系统管理是导航展示分组，页面及自定义子树来自同一份服务端授权目录。 */
const systemNavigation = computed<NavNode[]>(() => {
  const children = navigation.value.items.flatMap((node) =>
    node.id === '04010000-0000-0000-0000-000000000001' && !node.path ? node.children : [node],
  )
  if (!children.length) return []
  return [
    {
      id: 'system-management-navigation',
      name: '系统管理',
      path: null,
      pageKey: null,
      iconKey: null,
      children,
    },
  ]
})
const platformName = ref('AI 研发平台')
const brandImages = ref<BrandImage[]>([])
const logoUrl = computed(() =>
  brandImageUrl(brandImages.value.find((image) => image.key === 'brand.logo')),
)
const backgroundUrl = computed(() =>
  brandImageUrl(brandImages.value.find((image) => image.key === 'brand.login-background')),
)
async function refreshBrand() {
  try {
    brandImages.value = await loadBrandImages()
  } catch {
    brandImages.value = []
  }
}
function brandUnavailable(key: string) {
  brandImages.value = brandImages.value.filter((image) => image.key !== key)
}
const homeGuidance = ref('')
async function refreshDisplay() {
  try {
    const display = await request<Record<string, string>>('/api/v1/app-display')
    platformName.value = display['platform.name'] || 'AI 研发平台'
    homeGuidance.value = display['home.guidance'] || ''
  } catch (failure) {
    window.console.warn('无法读取应用展示配置，使用默认值', failure)
    platformName.value = 'AI 研发平台'
    homeGuidance.value = ''
  }
}
async function refreshNavigation() {
  if (!authenticated.value) return
  try {
    if (!(await refreshAccess())) return
    navigationError.value = ''
  } catch (e) {
    if (authenticated.value) navigationError.value = e instanceof Error ? e.message : '导航加载失败'
  }
}
import LoginPanel from '../features/security/LoginPanel.vue'
const AccountPage = defineAsyncComponent(() => import('../features/security/pages/AccountPage.vue'))
const Inbox = defineAsyncComponent(
  () => import('../features/system-management/components/NoticeInbox.vue'),
)
const FileList = defineAsyncComponent(
  () => import('../features/system-management/components/FileList.vue'),
)
const SetPasswordPage = defineAsyncComponent(
  () => import('../features/security/pages/SetPasswordPage.vue'),
)
const labels: Record<string, string> = Object.fromEntries([
  ...pages.map((p) => [p.pageKey, p.name]),
  ['account', '个人账户'],
  ['personal-notices', '站内通知'],
  ['personal-files', '我的文件'],
])
const setupToken = ref(initialSetupToken)
const route = useRoute()
const section = computed(() => route.path.replace(/^\//, '') || 'organization')
const personalSections = ['account', 'personal-notices', 'personal-files']
/** 页面入口只依据菜单集合；有页面授权但缺接口时，由页面显示具体请求错误。 */
function hasPage(key: string): boolean {
  const visit = (nodes: Navigation['items']): boolean =>
    nodes.some((n) => n.path === '#' + key || visit(n.children))
  return access.value.bootstrap || visit(navigation.value.items)
}
const currentSection = computed(() =>
  section.value === 'login' || (section.value === 'organization' && !hasPage('organization'))
    ? 'account'
    : section.value,
)
const sectionAllowed = computed(
  () =>
    personalSections.includes(currentSection.value) ||
    !routePages['/' + currentSection.value] ||
    hasPage(currentSection.value),
)
const pageKey = computed(() => routePages['/' + currentSection.value] || currentSection.value)
const ready = ref(false),
  authenticated = ref(false),
  username = ref(''),
  error = ref('')
const unreadCount = ref<number | null>(null)
let unreadRequest = 0
async function refreshUnread() {
  const token = ++unreadRequest
  if (!authenticated.value) {
    unreadCount.value = null
    return
  }
  try {
    const { count } = await request<{ count: number }>('/api/v1/me/notices/unread-count')
    if (token === unreadRequest && authenticated.value) unreadCount.value = count
  } catch {
    if (token === unreadRequest) unreadCount.value = null
  }
}
async function session() {
  error.value = ''
  clearAccess()
  try {
    const value = await request<{
      authenticated: boolean
      username?: string
      authorities?: string[]
    }>('/api/v1/session')
    authenticated.value = value.authenticated
    void refreshUnread()
    if (value.authenticated) await Promise.all([refreshNavigation(), refreshDisplay()])
    username.value = value.username || ''
  } catch (e) {
    error.value = e instanceof Error ? e.message : '连接失败'
  } finally {
    ready.value = true
  }
}
/** 浏览器前进/后退保持导航与页面一致。 */
watch(
  () => route.path,
  () => {
    if (authenticated.value) void refreshNavigation()
  },
)
function expired() {
  authenticated.value = false
  navigationError.value = ''
  clearAccess()
}
async function logout() {
  await request('/api/v1/session/logout', { method: 'POST' })
  expired()
}
function focused() {
  if (authenticated.value) void refreshNavigation()
  void refreshUnread()
}
onMounted(() => {
  window.addEventListener('focus', focused)
  window.addEventListener('session-expired', expired)
  window.addEventListener('navigation-changed', refreshNavigation)
  window.addEventListener('app-display-changed', refreshDisplay)
  window.addEventListener('brand-display-changed', refreshBrand)
  window.addEventListener('notice-unread-changed', refreshUnread)
  void refreshBrand()
  void session()
})
onUnmounted(() => {
  window.removeEventListener('focus', focused)
  window.removeEventListener('session-expired', expired)
  window.removeEventListener('navigation-changed', refreshNavigation)
  window.removeEventListener('app-display-changed', refreshDisplay)
  window.removeEventListener('brand-display-changed', refreshBrand)
  window.removeEventListener('notice-unread-changed', refreshUnread)
})
</script>
<template>
  <SetPasswordPage
    v-if="setupToken"
    :token="setupToken"
    @completed="
      () => {
        setupToken = ''
        session()
      }
    "
  />
  <div v-else-if="!ready" class="startup" role="status">正在连接研发平台…</div>
  <div v-else-if="error" class="startup">
    <el-result icon="error" title="暂时无法连接" :sub-title="error"
      ><template #extra><el-button @click="session">重试</el-button></template></el-result
    >
  </div>
  <LoginPanel
    v-else-if="!authenticated"
    :logo-url="logoUrl"
    :background-url="backgroundUrl"
    @logged-in="session"
    @brand-unavailable="brandUnavailable"
  />
  <WorkbenchShell
    v-else
    :nodes="systemNavigation"
    :section="currentSection"
    :label="labels[pageKey] || currentSection"
    :name="platformName"
    :logo="logoUrl"
    :username="username"
    :unread="unreadCount"
    @logout="logout"
    @refresh-unread="refreshUnread"
    @brand-unavailable="brandUnavailable('brand.logo')"
  >
    <div v-if="navigationError">
      <el-alert :title="navigationError" type="warning" :closable="false" />
      <el-button @click="refreshNavigation">重试导航</el-button>
    </div>
    <el-result
      v-if="!sectionAllowed"
      icon="warning"
      title="当前无权访问或数据范围尚未就绪"
      sub-title="请联系管理员核对角色与数据授权。"
    />
    <template v-else-if="currentSection === 'account'">

      <AccountPage :guidance="homeGuidance" />
    </template>
    <Inbox v-else-if="currentSection === 'personal-notices'" />
    <FileList v-else-if="currentSection === 'personal-files'" />
    <RouterView v-else-if="routePages[route.path]" />
    <el-result v-else icon="warning" title="页面未随当前版本发布" />
  </WorkbenchShell>
</template>
