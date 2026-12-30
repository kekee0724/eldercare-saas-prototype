import { rawRequest, ApiError, API_BASE } from './http'
import { getSession, saveSession, clearSession, setPendingAction } from './session'

export { ApiError, API_BASE }

/** 统一请求：令牌来自当前机构会话，不自动回退演示快捷登录；401 尝试刷新，失败则回到选机构页。 */
export async function request<T>(path: string, method: 'GET' | 'POST' | 'PUT' | 'DELETE' = 'GET',
                                 data?: unknown): Promise<T> {
  const auth = getSession()
  if (!auth?.accessToken) {
    setPendingAction('home')
    uni.reLaunch({ url: '/pages/tenant/phone' })
    throw new ApiError(401, '请先输入手机号并验证验证码，再选择机构')
  }
  let res = await rawRequest<T>(path, method, data, auth.accessToken)
  if (res.statusCode === 401 && auth.refreshToken) {
    try {
      const refreshed = await rawRequest<typeof auth>('/auth/refresh', 'POST', { refreshToken: auth.refreshToken })
      if (refreshed.statusCode === 200 && refreshed.body.code === 0) {
        const merged = {
          ...auth, ...refreshed.body.data,
          tenantName: auth.displayName,
          tenantTypeName: auth.tenantTypeNameLabel,
          communityLabel: auth.communityLabelText
        }
        saveSession(merged, undefined, auth.loginMode)
        res = await rawRequest<T>(path, method, data, refreshed.body.data.accessToken)
      } else {
        clearSession()
        setPendingAction('home')
        uni.reLaunch({ url: '/pages/tenant/phone' })
      }
    } catch (e) {
      clearSession()
      setPendingAction('home')
      uni.reLaunch({ url: '/pages/tenant/phone' })
    }
  }
  const body = res.body
  if (res.statusCode >= 200 && res.statusCode < 300 && body && body.code === 0) {
    return body.data
  }
  if (res.statusCode === 403) {
    const msg = body?.message || '这个服务站暂时停止服务了，请联系社区工作人员'
    uni.showToast({ icon: 'none', title: msg, duration: 3500 })
    throw new ApiError(403, msg)
  }
  const msg = body?.message || `服务暂时异常（${res.statusCode}），请稍后重试`
  uni.showToast({ icon: 'none', title: msg, duration: 3500 })
  throw new ApiError(body?.code ?? res.statusCode, msg)
}
