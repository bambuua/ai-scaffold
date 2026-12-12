<script setup lang="ts">
import { displayTime } from '../../../shared/time'
import { onMounted, ref } from 'vue'
import { authentication, authOptions, type AuthSummary } from '../api'
import { write } from '../../../shared/http/client'
import Reauthentication from './Reauthentication.vue'
import StateBanner from '../../../shared/ui/StateBanner.vue'
const props = defineProps<{ userId: string }>()
const summary = ref<AuthSummary>(),
  error = ref(''),
  busy = ref(false),
  reason = ref(''),
  link = ref(''),
  expiresAt = ref(''),
  subject = ref(''),
  ssoEnabled = ref(false),
  confirmLockout = ref(false)
const action = ref<'INITIAL_PASSWORD' | 'RESET_PASSWORD' | 'BIND' | 'REVOKE'>(),
  confirming = ref(false)
async function load() {
  try {
    summary.value = await authentication(props.userId)
    ssoEnabled.value = (await authOptions()).sso.enabled
  } catch (e) {
    error.value = e instanceof Error ? e.message : '认证摘要加载失败'
  }
}
async function execute() {
  confirming.value = false
  busy.value = true
  error.value = ''
  link.value = ''
  try {
    const body = { version: summary.value!.version, reason: reason.value }
    if (action.value === 'BIND' || action.value === 'REVOKE') {
      await write(
        `/api/v1/users/${props.userId}/oidc-binding${action.value === 'REVOKE' ? '/revoke' : ''}`,
        {
          ...body,
          subject: action.value === 'BIND' ? subject.value : undefined,
          confirmLockout: action.value === 'REVOKE' ? confirmLockout.value : undefined,
        },
      )
    } else {
      const result = await write<{ setupUrl: string; expiresAt: string }>(
        `/api/v1/users/${props.userId}/password-tickets`,
        { ...body, purpose: action.value },
      )
      link.value = result.setupUrl
      expiresAt.value = result.expiresAt
    }
    action.value = undefined
    reason.value = ''
    await load()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '认证操作失败，请刷新后重试'
  } finally {
    busy.value = false
  }
}
onMounted(load)
</script>
<template>
  <section class="workbench-panel credential-card">
    <div class="panel-header"><h3>账户认证</h3></div>
    <StateBanner :message="error" />
    <template v-if="summary"
      ><el-descriptions :column="1" border
        ><el-descriptions-item label="本地密码">{{
          summary.passwordState === 'READY'
            ? '已设置'
            : summary.passwordState === 'UNSET'
              ? '未设置'
              : '待重新设置'
        }}</el-descriptions-item
        ><el-descriptions-item label="当前可登录"
          >{{ summary.canAuthenticate ? '是' : '否'
          }}{{ summary.localTemporarilyLocked ? '（密码暂时锁定）' : '' }}</el-descriptions-item
        ><el-descriptions-item label="企业身份">{{
          summary.binding ? `${summary.binding.subject} · ${summary.binding.state}` : '未绑定'
        }}</el-descriptions-item></el-descriptions
      >
      <div class="credential-actions">
      <el-button
        v-action="'auth.password.issue'"
        :loading="busy"
        @click="
          () => {
            action = summary?.passwordState === 'UNSET' ? 'INITIAL_PASSWORD' : 'RESET_PASSWORD'
            link = ''
          }
        "
        >{{
          summary.passwordState === 'UNSET' ? '发放首次设置链接' : '协助重置密码'
        }}</el-button><el-button
        v-action="'auth.oidc.bind'"
        v-if="ssoEnabled && !summary.hasActiveSsoBinding"
        @click="action = 'BIND'"
        >绑定企业身份</el-button
      ><el-button
        v-action="'auth.oidc.revoke'"
        v-if="summary.hasActiveSsoBinding"
        @click="action = 'REVOKE'"
        >撤销企业绑定</el-button
      >
      </div>
    </template>
    <template v-if="link"
      ><StateBanner
        type="warning"
        message="设置链接仅本次展示，请经可信渠道交付；关闭详情后无法找回。"
      />
      <p class="one-time-link"><code class="code-pill">{{ link }}</code></p>
      <p>过期时间：{{ displayTime(expiresAt) }}</p>
      <el-button @click="link = ''">已交付，隐藏链接</el-button></template
    >
    <el-dialog
      v-if="action"
      :model-value="true"
      title="确认认证变更"
      width="min(520px, 95vw)"
      append-to-body
      @close="action = undefined"
      ><p v-if="action === 'RESET_PASSWORD'">
        发放后立即使旧密码和全部会话失效，链接过期不会恢复旧密码。
      </p>
      <el-form label-position="top"
        ><el-form-item v-if="action === 'BIND'" label="可信企业身份 subject"
          ><el-input v-model="subject" :maxlength="255" /></el-form-item
        ><el-form-item label="核验依据与操作原因"
          ><el-input
            v-model="reason"
            type="textarea"
            :maxlength="500"
            show-word-limit /></el-form-item
        ><el-checkbox v-if="action === 'REVOKE'" v-model="confirmLockout"
          >已确认：若无可用本地密码，该用户将无法登录</el-checkbox
        ></el-form
      ><template #footer
        ><el-button @click="action = undefined">取消</el-button
        ><el-button
          type="primary"
          :disabled="!reason.trim() || (action === 'BIND' && !subject)"
          @click="confirming = true"
          >确认身份并执行</el-button
        ></template
      ></el-dialog
    >
    <Reauthentication v-if="confirming" @confirmed="execute" @close="confirming = false" />
  </section>
</template>

<style scoped>
.credential-card {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.credential-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.credential-actions .el-button + .el-button {
  margin-left: 0;
}
.one-time-link {
  margin: 0;
  word-break: break-all;
}
</style>
