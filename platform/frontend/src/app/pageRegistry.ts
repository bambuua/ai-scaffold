import { defineAsyncComponent } from 'vue'
import type { Component } from 'vue'

/** 仅构建期已存在的组件可被元信息引用，数据库不提供源码路径。 */
const components = import.meta.glob('../features/**/pages/*Page.vue')
/** 模块声明是页面入口的唯一人工维护源。 */
const modules = import.meta.glob<{
  default: { pageKey: string; path: string; component: string }[]
}>('../features/*/page.meta.json', { eager: true })
/** 前端发布时注册的站内路径与页面键。 */
export const routePages: Record<string, string> = Object.create(null)
export const pageComponents: Record<string, Component> = {}
for (const [file, metadata] of Object.entries(modules)) {
  const module = file.slice(0, file.lastIndexOf('/'))
  for (const page of metadata.default) {
    routePages[page.path.replace(/^#\/?/, '/')] = page.pageKey
    const loader = components[module + '/' + page.component]
    if (!loader || pageComponents[page.pageKey])
      throw new Error('页面组件缺失或重复：' + page.pageKey)
    pageComponents[page.pageKey] = defineAsyncComponent(loader as () => Promise<Component>)
  }
}
