export interface ApiEnvelope<T> {
  code: number
  message: string
  data: T
  timestamp: string
}

const ENV_BASE = (import.meta.env.VITE_API_BASE_URL as string | undefined) || ''
const host = typeof window !== 'undefined' && window.location.hostname ? window.location.hostname : '127.0.0.1'
export const API_BASE = ENV_BASE || `http://${host}:8081/api`

export class ApiError extends Error {
  code: number
  constructor(code: number, message: string) {
    super(message)
    this.code = code
  }
}

export function request<T>(path: string, method: 'GET' | 'POST' | 'PUT' | 'DELETE' = 'GET', data?: unknown): Promise<T> {
  return new Promise((resolve, reject) => {
    uni.request({
      url: `${API_BASE}${path}`,
      method,
      data,
      timeout: 8000,
      header: { 'Content-Type': 'application/json' },
      success: (res) => {
        const body = res.data as ApiEnvelope<T>
        if (res.statusCode >= 200 && res.statusCode < 300 && body && body.code === 0) {
          resolve(body.data)
          return
        }
        const msg = body?.message || `后端返回异常状态码 ${res.statusCode}`
        uni.showToast({ icon: 'none', title: msg, duration: 3500 })
        reject(new ApiError(body?.code ?? res.statusCode, msg))
      },
      fail: (err) => {
        const msg = `无法连接后端 API（${API_BASE}）：${err.errMsg || '网络异常'}。请先启动 Spring Boot 与 MySQL/Redis。`
        uni.showToast({ icon: 'none', title: '无法连接后端 API，请检查服务', duration: 3500 })
        reject(new ApiError(-1, msg))
      }
    })
  })
}
