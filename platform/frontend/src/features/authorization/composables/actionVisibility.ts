import { reactive, watchEffect } from 'vue'
import type { Directive } from 'vue'
import { access, visibleActions } from './useAccess'

/** 当前导航返回的可见按钮，只有内存状态，不是授权凭据。 */
export { visibleActions }

/**
 * 只计算展示；真实API始终独立校验。隐藏按钮不会撤销已有动作授权。
 */
export function actionVisible(code: string) {
  return access.value.bootstrap || visibleActions.value.includes(code)
}

const effects = new WeakMap<HTMLElement, { state: { code: string }; stop: () => void }>()
/** 成熟Vue指令机制仅同步按钮展示，不复制服务端安全逻辑。 */
export const actionDirective: Directive<HTMLElement, string> = {
  mounted(el, binding) {
    const state = reactive({ code: binding.value })
    const original = el.style.display
    const stop = watchEffect(() => {
      el.style.display = actionVisible(state.code) ? original : 'none'
    })
    effects.set(el, { state, stop })
  },
  updated(el, binding) {
    const effect = effects.get(el)
    if (effect) effect.state.code = binding.value
  },
  unmounted(el) {
    effects.get(el)?.stop()
    effects.delete(el)
  },
}
