import { createRouter, createWebHashHistory } from 'vue-router'
import { pageComponents, routePages } from './pageRegistry'

/** 在路由初始化和任何请求之前取出旧版设置密码票据。 */
const fragment = window.location.hash.slice(1)
const [legacyPath, query] = fragment.replace(/^\//, '').split('?', 2)
export const initialSetupToken =
  legacyPath === 'set-password' ? new URLSearchParams(query).get('token') || '' : ''

if (legacyPath === 'set-password' && query) {
  window.history.replaceState(null, '', window.location.pathname + window.location.search + '#/')
} else if (fragment && !fragment.startsWith('/')) {
  // 替换历史当前项，让旧书签可继续使用，且返回键不会落入重复重定向。
  window.history.replaceState(window.history.state, '', '#/' + fragment)
}

export const router = createRouter({
  history: createWebHashHistory(),
  routes: [
    ...Object.entries(routePages).map(([path, key]) => ({
      path,
      name: key,
      component: pageComponents[key],
    })),
    { path: '/', redirect: '/organization' },
    {
      path: '/:pathMatch(.*)*',
      component: { render: () => null },
    },
  ],
})
