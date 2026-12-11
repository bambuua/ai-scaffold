import { createApp, h } from 'vue'
import { ElConfigProvider, ElLoading } from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import 'element-plus/es/components/loading/style/css'
import 'element-plus/es/components/message/style/css'
import { actionDirective } from './features/authorization/composables/actionVisibility'
import App from './app/App.vue'
import { router } from './app/router'
import 'element-plus/theme-chalk/dark/css-vars.css'
import './app/styles.css'
import './app/layouts/workbench.css'
/** 组件模板由构建插件按需引入；全局装配中文上下文、加载与动作展示指令；指令不能替代服务端授权。 */
const app = createApp({ render: () => h(ElConfigProvider, { locale: zhCn }, () => h(App)) })
  .use(router)
  .directive('action', actionDirective)
  .directive('loading', ElLoading.directive)
void router.isReady().then(() => app.mount('#app'))
