import { request, write } from '../../shared/http/client'
export interface AuthSummary {
  version: number
  passwordState: 'UNSET' | 'READY' | 'RESET_REQUIRED'
  canAuthenticate: boolean
  localTemporarilyLocked: boolean
  hasActiveSsoBinding: boolean
  binding?: { subject: string; issuer: string; state: string }
}
export interface AuthOptions {
  registrationMode: 'CLOSED' | 'APPROVAL'
  sso: { enabled: boolean; displayName: string; entryUrl: string }
}
export const authOptions = () => request<AuthOptions>('/api/v1/auth/options')
export const authentication = (id: string) =>
  request<AuthSummary>(`/api/v1/users/${id}/authentication`)
/** 敏感操作前由服务端验证当前密码，前端不保存密码或认证凭证。 */
export const reauthenticate = (currentPassword: string) =>
  write('/api/v1/auth/reauthenticate', { currentPassword })
