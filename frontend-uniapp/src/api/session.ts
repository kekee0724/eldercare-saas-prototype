import { rawRequest } from './http'

export interface TenantDirectoryItem {
  tenantId: string
  tenantType: string
  tenantTypeName: string
  displayName: string
  communityLabel: string
  status: string
  isDemo: boolean
  demoPhone?: string
  demoCode?: string
  demoRole?: string
  demoUsername?: string
  latitude?: number | null
  longitude?: number | null
  distanceKm?: number | null
  defaultTenant?: boolean
  nearestTenant?: boolean
  selectionHint?: string
}

export interface LocationState {
  lat: number
  lng: number
  source: 'DEVICE' | 'DEMO'
  note: string
}

export const DEMO_LOCATION: LocationState = {
  lat: 30.2741,
  lng: 120.1551,
  source: 'DEMO',
  note: '演示位置 · 定位权限未授予'
}

let cachedLocation: LocationState | null = null

/** 定位权限被拒绝或不可用时回退演示位置并显式标注，不伪造设备定位。 */
export function resolveLocation(): Promise<LocationState> {
  if (cachedLocation) return Promise.resolve(cachedLocation)
  return new Promise((resolve) => {
    let done = false
    const finish = (loc: LocationState) => {
      if (done) return
      done = true
      cachedLocation = loc
      resolve(loc)
    }
    const timer = setTimeout(() => finish(DEMO_LOCATION), 3000)
    try {
      uni.getLocation({
        type: 'wgs84',
        isHighAccuracy: false,
        success: (res) => {
          clearTimeout(timer)
          if (typeof res.latitude === 'number' && typeof res.longitude === 'number') {
            finish({ lat: res.latitude, lng: res.longitude, source: 'DEVICE', note: '设备定位' })
          } else {
            finish(DEMO_LOCATION)
          }
        },
        fail: () => { clearTimeout(timer); finish(DEMO_LOCATION) }
      })
    } catch (e) {
      clearTimeout(timer)
      finish(DEMO_LOCATION)
    }
  })
}

export function getLocationState(): LocationState {
  return cachedLocation || DEMO_LOCATION
}

export function locationQuery(loc?: LocationState): string {
  return loc && loc.source === 'DEVICE' ? `&lat=${loc.lat}&lng=${loc.lng}` : ''
}

export function formatDistanceKm(km?: number | null): string {
  return typeof km === 'number' ? `${km} km` : ''
}

export interface TenantTypeItem {
  tenantType: string
  name: string
}

export interface BoundTenantItem {
  tenantId: string
  tenantName: string
  tenantType: string
  tenantTypeName: string
  communityLabel: string
  elderUserId: number
  elderName: string
  familyUserId?: number
  familyName?: string
  lastUsed: boolean
  latitude?: number | null
  longitude?: number | null
  distanceKm?: number | null
  defaultTenant?: boolean
  nearestTenant?: boolean
  selectionHint?: string
}

export interface AuthTokens {
  accessToken: string
  refreshToken: string
  tenantId: string
  role: string
  tenantName?: string
  tenantTypeName?: string
  communityLabel?: string
}

export interface SessionState extends AuthTokens {
  displayName: string
  tenantTypeNameLabel: string
  communityLabelText: string
  roleLabel: string
  loginMode: 'SMS' | 'DEMO_QUICK'
  demoCode?: string
}

export interface TenantUsers {
  elderId: number
  familyId: number
  caregiverId: number
  elderName: string
  familyName: string
  caregiverName: string
  empty: boolean
}

const SESSION_KEY = 'eldercare_session'
const USERS_KEY = 'eldercare_tenant_users'
const PENDING_KEY = 'eldercare_pending_action'

export type PendingAction = 'appointment' | 'orders' | 'health' | 'voice' | 'tasks' | 'call' | 'home' | null

/** 未登录点击关键功能时记住目标，登录成功后直达，不丢上下文。 */
export function setPendingAction(action: Exclude<PendingAction, null>) {
  try { uni.setStorageSync(PENDING_KEY, action) } catch (e) {}
}

export function takePendingAction(): PendingAction {
  try {
    const raw = uni.getStorageSync(PENDING_KEY)
    uni.removeStorageSync(PENDING_KEY)
    return (raw || null) as PendingAction
  } catch (e) { return null }
}

export function clearPendingAction() {
  try { uni.removeStorageSync(PENDING_KEY) } catch (e) {}
}

export function getSession(): SessionState | null {
  try {
    const raw = uni.getStorageSync(SESSION_KEY)
    if (!raw) return null
    const s = typeof raw === 'string' ? JSON.parse(raw) : raw
    return s?.accessToken ? s : null
  } catch (e) { return null }
}

export function getTenantUsers(): TenantUsers {
  try {
    const raw = uni.getStorageSync(USERS_KEY)
    if (raw) {
      const u = typeof raw === 'string' ? JSON.parse(raw) : raw
      if (u && typeof u.elderId === 'number') return u
    }
  } catch (e) {}
  return { elderId: 0, familyId: 0, caregiverId: 0, elderName: '', familyName: '', caregiverName: '', empty: true }
}

/** 切换机构时清除令牌、租户身份与页面缓存；语言与大字偏好保留。 */
export function clearSession() {
  try {
    uni.removeStorageSync(SESSION_KEY)
    uni.removeStorageSync(USERS_KEY)
    uni.removeStorageSync(PENDING_KEY)
    const info = uni.getStorageInfoSync()
    for (const key of (info.keys || [])) {
      if (key.startsWith('eldercare_cache_') || key.startsWith('eldercare_page_')) {
        uni.removeStorageSync(key)
      }
    }
  } catch (e) {}
}

export function saveSession(auth: AuthTokens, directory: TenantDirectoryItem | undefined, loginMode: 'SMS' | 'DEMO_QUICK') {
  const session: SessionState = {
    ...auth,
    displayName: directory?.displayName || auth.tenantName || '',
    tenantTypeNameLabel: directory?.tenantTypeName || auth.tenantTypeName || '',
    communityLabelText: directory?.communityLabel || auth.communityLabel || '',
    roleLabel: roleToLabel(auth.role),
    loginMode,
    demoCode: directory?.demoCode
  }
  uni.setStorageSync(SESSION_KEY, JSON.stringify(session))
  return session
}

export function roleToLabel(role: string): string {
  const map: Record<string, string> = {
    STAFF: '工作人员', ADMIN: '管理员', FAMILY: '家属', CAREGIVER: '护理员', ELDER: '长辈'
  }
  return map[role] || '演示访客'
}

export async function publicTenantTypes(): Promise<{ items: TenantTypeItem[] }> {
  const res = await rawRequest<{ items: TenantTypeItem[]; publicReadOnly: boolean }>('/public/tenant-types')
  if (res.statusCode !== 200 || res.body.code !== 0) throw new Error('机构类型加载失败')
  return res.body.data
}

export async function publicTenants(type?: string, loc?: LocationState): Promise<{
  items: TenantDirectoryItem[]
  locationSource?: string
  locationNote?: string
}> {
  const sep = type ? '?' : (loc ? '?' : '')
  const parts: string[] = []
  if (type) parts.push(`type=${encodeURIComponent(type)}`)
  if (loc && loc.source === 'DEVICE') parts.push(`lat=${loc.lat}&lng=${loc.lng}`)
  const res = await rawRequest<{ items: TenantDirectoryItem[]; publicFieldsOnly: boolean; locationSource?: string; locationNote?: string }>(
    `/public/tenants${sep}${parts.join('&')}`)
  if (res.statusCode !== 200 || res.body.code !== 0) throw new Error('机构列表加载失败')
  return res.body.data
}

export interface PhoneVerifyResult {
  phoneVerifyToken: string
  verified: boolean
  loginOrder: string
  bound: boolean
  phone?: string
  maskedPhone?: string
  tenants: BoundTenantItem[]
  defaultTenantId?: string
  nearestTenantId?: string
  tenantId?: string
  tenantName?: string
  elderName?: string
  locationSource?: string
  locationNote?: string
  message?: string
}

/** 第 1 步发码：仅手机号，不要求也不暴露机构。 */
export async function sendPhoneCode(phone: string): Promise<{ demoCode?: string; phoneVerifiedStep?: string }> {
  const res = await rawRequest<{ demoCode?: string; phoneVerifiedStep?: string }>('/auth/sms-code', 'POST', { phone })
  if (res.statusCode !== 200 || res.body.code !== 0) throw new Error(res.body?.message || '验证码发送失败')
  return res.body.data
}

/** 第 1 步验证：手机号 + 验证码完成身份验证，签发机构选择凭证并带出已绑定机构。 */
export async function verifyPhone(phone: string, code: string, loc?: LocationState): Promise<PhoneVerifyResult> {
  const res = await rawRequest<PhoneVerifyResult>(`/auth/phone-verify${locationQuery(loc)}`, 'POST', { phone, code })
  if (res.statusCode !== 200 || res.body.code !== 0 || !res.body.data?.phoneVerifyToken) {
    throw new Error(res.body?.message || '手机号验证失败，请核对验证码')
  }
  return res.body.data
}

/** 第 2 步：凭已验证手机号凭证查询绑定机构，未验证时后端返回 401。 */
export async function verifiedPhoneBinding(verifyToken: string, phone: string, loc?: LocationState): Promise<{
  bound: boolean
  verifiedPhone?: boolean
  tenants: BoundTenantItem[]
  defaultTenantId?: string
  nearestTenantId?: string
  locationSource?: string
  locationNote?: string
}> {
  const res = await rawRequest<{
    bound: boolean
    verifiedPhone?: boolean
    tenants: BoundTenantItem[]
    defaultTenantId?: string
    nearestTenantId?: string
    locationSource?: string
    locationNote?: string
  }>(`/public/phone-binding?phone=${encodeURIComponent(phone)}${locationQuery(loc)}`,
    'GET', undefined, undefined, verifyToken)
  if (res.statusCode !== 200 || res.body.code !== 0) throw new Error(res.body?.message || '绑定机构列表加载失败')
  return res.body.data
}

/** 已登录会话查询多机构绑定（用于家属多机构下单）：会话本身就经手机号验证码验证。 */
export async function authenticatedPhoneBinding(phone: string, loc?: LocationState): Promise<{
  bound: boolean
  tenants: BoundTenantItem[]
  defaultTenantId?: string
  nearestTenantId?: string
  locationSource?: string
  locationNote?: string
}> {
  const session = getSession()
  const res = await rawRequest<{
    bound: boolean
    tenants: BoundTenantItem[]
    defaultTenantId?: string
    nearestTenantId?: string
    locationSource?: string
    locationNote?: string
  }>(`/public/phone-binding?phone=${encodeURIComponent(phone)}${locationQuery(loc)}`,
    'GET', undefined, session?.accessToken)
  if (res.statusCode !== 200 || res.body.code !== 0) throw new Error(res.body?.message || '绑定机构列表加载失败')
  return res.body.data
}

/** 第 2 步登录：仅接受已验证手机号凭证与所选机构，禁止未验手机号先选机构。 */
export async function phoneLogin(verifyToken: string, tenantId?: string): Promise<SessionState> {
  const res = await rawRequest<AuthTokens>('/auth/phone-login', 'POST',
    { phoneVerifyToken: verifyToken, tenantId })
  if (res.statusCode !== 200 || res.body.code !== 0 || !res.body.data?.accessToken) {
    throw new Error(res.body?.message || '登录失败，请选择已绑定机构')
  }
  const activeTenant = res.body.data.tenantId
  const directory = await findDirectoryItem(activeTenant)
  const session = saveSession(res.body.data, directory, 'SMS')
  await refreshTenantUsers()
  return session
}

async function findDirectoryItem(tenantId: string): Promise<TenantDirectoryItem | undefined> {
  try {
    const { items } = await publicTenants()
    return items.find(i => i.tenantId === tenantId)
  } catch (e) { return undefined }
}

export async function refreshTenantUsers(): Promise<TenantUsers> {
  const { request } = await import('./request')
  const users = await request<Array<{ id: number; name: string; role: string }>>('/users')
  const elder = users.find(u => u.role === 'ELDER')
  const family = users.find(u => u.role === 'FAMILY')
  const caregiver = users.find(u => u.role === 'CAREGIVER')
  const result: TenantUsers = {
    elderId: elder?.id || 0,
    familyId: family?.id || 0,
    caregiverId: caregiver?.id || 0,
    elderName: elder?.name || '',
    familyName: family?.name || '',
    caregiverName: caregiver?.name || '',
    empty: !elder
  }
  uni.setStorageSync(USERS_KEY, JSON.stringify(result))
  return result
}

export function requireSession(): SessionState | null {
  const s = getSession()
  if (!s) {
    uni.reLaunch({ url: '/pages/tenant/phone' })
    return null
  }
  return s
}
