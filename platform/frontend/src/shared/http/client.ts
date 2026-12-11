/** HTTP错误保留稳定业务码和追踪标识，页面据此反馈且不泄露内部异常。 */
export class ApiFailure extends Error {
  constructor(
    public status: number,
    public code: string,
    message: string,
    public traceId?: string,
    public details?: Record<string, unknown>,
  ) {
    super(message)
  }
}
interface Csrf {
  token: string
  headerName: string
}
/** 写请求每次取当前会话的CSRF，避免登录后继续使用已轮换令牌。 */
export async function request<T>(path: string, options: RequestInit = {}): Promise<T> {
  const method = options.method || 'GET'
  const headers = new Headers(options.headers)
  headers.set('Accept', 'application/json')
  if (method !== 'GET' && method !== 'HEAD') {
    const csrf = await request<Csrf>('/api/v1/session/csrf')
    headers.set(csrf.headerName, csrf.token)
  }
  const response = await fetch(path, { ...options, headers, credentials: 'same-origin' })
  if (!response.ok) {
    const data = await response.json().catch(() => ({}))
    // 当前密码验证失败不等于会话失效，保留表单以便重新验证；真正失效仍立即退出。
    if (response.status === 401 && data.code !== 'AUTHENTICATION_FAILED')
      window.dispatchEvent(new Event('session-expired'))
    throw new ApiFailure(
      response.status,
      data.code || 'HTTP_ERROR',
      data.message || '请求失败，请重试',
      data.traceId,
      data.details,
    )
  }
  if (response.status === 204 || response.headers.get('content-length') === '0')
    return undefined as T
  const envelope = (await response.json()) as {
    code: string
    message: string
    data: T
    traceId?: string
    details?: Record<string, unknown>
  }
  if (envelope.code !== 'SUCCESS')
    throw new ApiFailure(
      response.status,
      envelope.code,
      envelope.message,
      envelope.traceId,
      envelope.details,
    )
  return envelope.data
}
/** 以JSON发送业务指令，传输层统一负责认证、CSRF及错误处理。 */
export function write<T>(
  path: string,
  body?: unknown,
  method = 'POST',
  headers?: HeadersInit,
): Promise<T> {
  return request<T>(path, {
    method,
    headers: { 'Content-Type': 'application/json', ...headers },
    body: body === undefined ? undefined : JSON.stringify(body),
  })
}
/** 文件下载保留服务端授权和错误检查，临时对象地址使用后立即释放。 */
export async function download(path: string, name: string): Promise<void> {
  const res = await fetch(path, { credentials: 'same-origin' })
  if (!res.ok) {
    const e = await res.json().catch(() => ({}))
    throw new Error(e.message || '下载失败')
  }
  const url = URL.createObjectURL(await res.blob())
  const link = document.createElement('a')
  link.href = url
  link.download = name
  link.click()
  URL.revokeObjectURL(url)
}
