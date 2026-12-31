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

const ENV_BASE = (import.meta.env.VITE_API_BASE_URL as string | undefined) || ''
// 生产/演示统一同源相对路径，经 Nginx 单入口网关转发到后端；不写死 host:8081
export const API_BASE = ENV_BASE || '/api'

export function rawRequest<T>(path: string, method: 'GET' | 'POST' | 'PUT' | 'DELETE' = 'GET',
                              data?: unknown, token?: string,
                              verifyToken?: string,
                              extraHeaders?: Record<string, string>): Promise<{ statusCode: number; body: ApiEnvelope<T> }> {
  return new Promise((resolve, reject) => {
    const header: Record<string, string> = { 'Content-Type': 'application/json' }
    if (token) header.Authorization = `Bearer ${token}`
    if (verifyToken) header['X-Phone-Verify-Token'] = verifyToken
    if (extraHeaders) Object.assign(header, extraHeaders)
    uni.request({
      url: `${API_BASE}${path}`,
      method,
      data,
      timeout: 8000,
      header,
      success: (res) => resolve({ statusCode: res.statusCode, body: res.data as ApiEnvelope<T> }),
      fail: (err) => reject(new ApiError(-1, `服务暂时无法连接，请稍后重试（${err.errMsg || '网络异常'}）`))
    })
  })
}
