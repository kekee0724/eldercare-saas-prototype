export interface ApiEnvelope<T> {
  code: number
  message: string
  data: T
  timestamp: string
}

export class ApiError extends Error {
  code: number
  constructor(code: number, message: string) {
    super(message)
    this.code = code
  }
}

interface AuthTokens {
  accessToken: string
  refreshToken: string
  tenantId: string
  role: string
}

const ENV_BASE = (import.meta.env.VITE_API_BASE_URL as string | undefined) || ''
// 生产/演示统一同源相对路径，经 Nginx 单入口网关转发到后端；不写死 host:8081
export const API_BASE = ENV_BASE || '/api'

let tokens: AuthTokens | null = null
let authPromise: Promise<AuthTokens> | null = null

function rawRequest<T>(path: string, method: 'GET' | 'POST' | 'PUT' | 'DELETE' = 'GET',
                       data?: unknown, token?: string): Promise<{ statusCode: number; body: ApiEnvelope<T> }> {
  return new Promise((resolve, reject) => {
    const header: Record<string, string> = { 'Content-Type': 'application/json' }
    if (token) header.Authorization = `Bearer ${token}`
    uni.request({
      url: `${API_BASE}${path}`,
      method,
      data,
      timeout: 8000,
      header,
      success: (res) => resolve({ statusCode: res.statusCode, body: res.data as ApiEnvelope<T> }),
      fail: (err) => reject(new ApiError(-1, `无法连接后端 API（${API_BASE}）：${err.errMsg || '网络异常'}`))
    })
  })
}

/**
 * 演示租户自动登录：JWT 仅驻留内存，不落 localStorage；租户与角色由服务端签发。
 * 演示边界：网页端固定登录公开演示租户 T-DEMO-001（青松社区养老站，社区养老站）；
 * 多租户选类型/选机构/验证码登录与切换隔离在 Android 预览版中提供（待界面确认）；
 * 微信登录尚未接通，仅演示绑定流程预览；生产短信服务商未接入。
 */
export async function ensureAuth(): Promise<AuthTokens> {
  if (tokens?.accessToken) return tokens
  if (authPromise) return authPromise
  authPromise = rawRequest<AuthTokens>('/auth/demo-login', 'POST')
    .then((r) => {
      if (r.statusCode !== 200 || r.body.code !== 0 || !r.body.data?.accessToken) {
        throw new ApiError(401, '演示租户认证失败')
      }
      tokens = r.body.data
      return tokens
    })
    .finally(() => { authPromise = null })
  return authPromise
}

export async function request<T>(path: string, method: 'GET' | 'POST' | 'PUT' | 'DELETE' = 'GET',
                                 data?: unknown): Promise<T> {
  const auth = await ensureAuth()
  let res = await rawRequest<T>(path, method, data, auth.accessToken)
  if (res.statusCode === 401 && auth.refreshToken) {
    try {
      const refreshed = await rawRequest<AuthTokens>('/auth/refresh', 'POST', { refreshToken: auth.refreshToken })
      if (refreshed.statusCode === 200 && refreshed.body.code === 0) {
        tokens = refreshed.body.data
        res = await rawRequest<T>(path, method, data, tokens.accessToken)
      }
    } catch (e) {
      tokens = null
    }
  }
  const body = res.body
  if (res.statusCode >= 200 && res.statusCode < 300 && body && body.code === 0) {
    return body.data
  }
  const msg = body?.message || `后端返回异常状态码 ${res.statusCode}`
  uni.showToast({ icon: 'none', title: msg, duration: 3500 })
  throw new ApiError(body?.code ?? res.statusCode, msg)
}
