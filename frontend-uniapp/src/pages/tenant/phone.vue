<script setup lang="ts">
import { ref, computed } from 'vue'
import { onMounted } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import {
  sendPhoneCode, verifyPhone, verifiedPhoneBinding, phoneLogin,
  takePendingAction, resolveLocation, formatDistanceKm,
  PhoneVerifyResult, BoundTenantItem, LocationState, DEMO_LOCATION
} from '../../api/session'
import { elderMode } from '../../api/elder-mode'
import { locale, setNavTitle } from '../../i18n'
import LangToggle from '../../components/LangToggle.vue'

/** 统一登录顺序：第 1 步手机号+验证码完成身份验证；第 2 步再选机构（默认最近机构、显示距离、可切换）。 */
const step = ref<1 | 2>(1)
const phone = ref('13800000001')
const code = ref('')
const demoCode = ref('')
const codeSent = ref(false)
const sending = ref(false)
const verifying = ref(false)
const submitting = ref(false)
const error = ref('')
const message = ref('')
const loading = ref(false)
const loc = ref<LocationState>(DEMO_LOCATION)
const verifyResult = ref<PhoneVerifyResult | null>(null)
const binding = ref<Awaited<ReturnType<typeof verifiedPhoneBinding>> | null>(null)
const selectedTenantId = ref('')

const boundTenants = computed<BoundTenantItem[]>(() => {
  if (step.value !== 2) return []
  return binding.value?.bound ? binding.value.tenants : (verifyResult.value?.bound ? verifyResult.value.tenants : [])
})
const verifiedToken = computed(() => verifyResult.value?.phoneVerifyToken || '')
const selectedTenant = computed(() => boundTenants.value.find(t => t.tenantId === selectedTenantId.value) || boundTenants.value[0] || null)

async function getCode() {
  if (sending.value || phone.value.trim().length !== 11) return
  sending.value = true
  error.value = ''
  message.value = ''
  try {
    const res = await sendPhoneCode(phone.value.trim())
    codeSent.value = true
    demoCode.value = res.demoCode || '246810'
    message.value = locale.value === 'zh'
      ? `演示验证码已生成：${demoCode.value}（仅演示机构可用，生产短信服务商未接入）`
      : `Demo code: ${demoCode.value} (demo organisations only; no production SMS provider)`
  } catch (e: any) {
    error.value = e?.message || (locale.value === 'zh' ? '验证码发送失败' : 'Failed to send code')
  } finally {
    sending.value = false
  }
}

async function verifyPhoneStep() {
  if (verifying.value || phone.value.trim().length !== 11 || code.value.trim().length < 4) return
  verifying.value = true
  error.value = ''
  message.value = ''
  try {
    const res = await verifyPhone(phone.value.trim(), code.value.trim(), loc.value)
    verifyResult.value = res
    if (!res.bound || !res.tenants.length) {
      error.value = res.message || (locale.value === 'zh'
        ? '这个手机号还没有绑定长辈，请联系社区工作人员登记后再登录'
        : 'No senior profile is bound to this phone; please register with the care station first')
      return
    }
    selectedTenantId.value = res.defaultTenantId || res.tenants[0].tenantId
    step.value = 2
    await refreshBinding()
  } catch (e: any) {
    error.value = e?.message || (locale.value === 'zh' ? '手机号验证失败，请核对验证码' : 'Phone verification failed')
  } finally {
    verifying.value = false
  }
}

async function refreshBinding() {
  if (!verifiedToken.value) return
  loading.value = true
  try {
    binding.value = await verifiedPhoneBinding(verifiedToken.value, phone.value.trim(), loc.value)
    if (binding.value?.bound && binding.value.tenants.length) {
      selectedTenantId.value = selectedTenantId.value || binding.value.defaultTenantId || binding.value.tenants[0].tenantId
    }
  } catch (e: any) {
    error.value = e?.message || (locale.value === 'zh' ? '已验证机构列表加载失败' : 'Failed to load verified organisations')
  } finally {
    loading.value = false
  }
}

function chooseBoundTenant(id: string) {
  if (step.value !== 2) return
  selectedTenantId.value = id
  error.value = ''
}

function backToPhone() {
  step.value = 1
  code.value = ''
  codeSent.value = false
  verifyResult.value = null
  binding.value = null
  selectedTenantId.value = ''
  error.value = ''
  message.value = ''
}

function afterLogin() {
  const pending = takePendingAction()
  const routes: Record<string, string> = {
    appointment: '/pages/family/appointment',
    orders: '/pages/family/orders',
    health: '/pages/family/health',
    voice: '/pages/index/index?voice=1',
    tasks: '/pages/caregiver/tasks',
    call: '/pages/index/index?call=1',
    home: '/pages/index/index'
  }
  uni.reLaunch({ url: routes[pending || 'home'] || '/pages/index/index' })
}

async function login() {
  if (submitting.value || step.value !== 2 || !selectedTenant.value) return
  submitting.value = true
  error.value = ''
  try {
    await phoneLogin(verifiedToken.value, selectedTenant.value.tenantId)
    afterLogin()
  } catch (e: any) {
    error.value = e?.message || (locale.value === 'zh' ? '登录失败，请重新选择机构' : 'Sign-in failed')
  } finally {
    submitting.value = false
  }
}

onShow(() => setNavTitle('nav.tenantPhone'))
onMounted(async () => {
  loc.value = await resolveLocation()
})
</script>

<template>
  <view :class="['page-wrap', { 'elder-mode': elderMode.enabled }]">
    <LangToggle />
    <view class="hero">
      <text class="hero-title">{{ locale === 'zh' ? '手机号验证码登录' : 'Phone Code Sign-in' }}</text>
      <text class="hero-sub">{{ locale === 'zh'
        ? '统一顺序：先输入手机号与验证码完成身份验证，再选择机构（默认最近机构、显示距离、可切换）'
        : 'Unified order: verify phone and code first, then choose an organisation (nearest by default, distances shown)' }}</text>
    </view>

    <view class="card location-note">
      <text>{{ loc.source === 'DEMO'
        ? (locale === 'zh' ? '演示位置 · 定位权限未授予，机构距离按演示坐标计算' : 'Demo location · permission denied, distances use demo coordinates')
        : (locale === 'zh' ? '设备定位已启用，机构距离按当前位置计算' : 'Device location enabled, distances use current position') }}</text>
    </view>

    <view v-if="error" class="card error-box">{{ error }}</view>

    <!-- 第 1 步：仅手机号和验证码，验证前不展示任何机构信息 -->
    <block v-if="step === 1">
      <view class="card">
        <text class="step-title">{{ locale === 'zh' ? '第 1 步 / 共 2 步：手机号身份验证' : 'Step 1 of 2: Phone Verification' }}</text>
        <text class="subtitle">{{ locale === 'zh'
          ? '未验证手机号前不展示机构列表，也不能先选机构。'
          : 'Organisations stay hidden until your phone number is verified; choosing an organisation first is not allowed.' }}</text>
        <view class="field">
          <text class="field-label">{{ locale === 'zh' ? '手机号' : 'Phone' }}</text>
          <input class="input" v-model="phone" type="number" maxlength="11" placeholder="13800000001" />
        </view>
        <view class="field">
          <text class="field-label">{{ locale === 'zh' ? '验证码（演示码 246810）' : 'Code (demo: 246810)' }}</text>
          <view class="code-row">
            <input class="input" v-model="code" type="number" maxlength="6" placeholder="246810" />
            <view class="btn secondary code-btn" :class="{ disabled: sending }" @click="getCode">
              {{ sending ? (locale === 'zh' ? '获取中…' : 'Sending…') : (locale === 'zh' ? '获取验证码' : 'Get code') }}
            </view>
          </view>
        </view>
        <text class="subtitle">{{ locale === 'zh'
          ? '仅演示机构可用固定演示验证码 246810；生产短信服务商未接入，微信登录未接通。'
          : 'Demo code 246810 applies to demo organisations only; no production SMS provider and no WeChat sign-in yet.' }}</text>
        <view v-if="message" class="voice-result">{{ message }}</view>
        <view class="btn" :class="{ disabled: verifying || phone.length !== 11 || code.length < 4 }" @click="verifyPhoneStep">
          {{ verifying ? (locale === 'zh' ? '验证中…' : 'Verifying…') : (locale === 'zh' ? '验证手机号并进入选机构' : 'Verify Phone & Continue') }}
        </view>
      </view>
    </block>

    <!-- 第 2 步：手机号已验证，显示绑定机构列表并选择 -->
    <block v-else>
      <view class="card">
        <text class="step-title">{{ locale === 'zh' ? '第 2 步 / 共 2 步：选择机构' : 'Step 2 of 2: Choose Organisation' }}</text>
        <text class="subtitle">{{ locale === 'zh'
          ? `手机号已验证 · ${verifyResult?.maskedPhone || ''} · 默认最近机构（最近使用优先、距离兜底）`
          : `Phone verified · ${verifyResult?.maskedPhone || ''} · nearest organisation by recent use or distance` }}</text>
        <text class="section-title">{{ locale === 'zh'
          ? `已绑定 ${boundTenants.length} 家机构 · 当前选择 ${selectedTenant?.tenantName || ''}`
          : `${boundTenants.length} organisations bound · selected ${selectedTenant?.tenantName || ''}` }}</text>
        <view v-if="loading" class="loading-box">{{ locale === 'zh' ? '正在按参考位置更新距离…' : 'Updating distances…' }}</view>
        <view v-for="item in boundTenants" :key="item.tenantId"
          class="org-choice" :class="{ active: item.tenantId === selectedTenant?.tenantId }"
          @click="chooseBoundTenant(item.tenantId)">
          <view class="row">
            <text class="title" style="margin:0">{{ item.tenantName }}</text>
            <text class="demo-pill">{{ locale === 'zh' ? '演示' : 'Demo' }}</text>
          </view>
          <text class="subtitle">{{ item.communityLabel }} · {{ item.tenantTypeName }}</text>
          <text class="distance">{{ formatDistanceKm(item.distanceKm) }} · {{ item.selectionHint }}</text>
        </view>
        <view class="btn" :class="{ disabled: submitting }" @click="login">
          {{ submitting ? (locale === 'zh' ? '登录中…' : 'Signing in…') : (locale === 'zh' ? '进入所选机构' : 'Enter Organisation') }}
        </view>
        <view class="btn secondary" @click="backToPhone">{{ locale === 'zh' ? '返回重输手机号' : 'Back to Phone Step' }}</view>
      </view>
    </block>
  </view>
</template>

<style scoped>
.hero { background: linear-gradient(135deg, #1E6F67, #0F4C46); color: #fff; border-radius: 16px; padding: 20px 18px; margin-bottom: 14px; }
.hero-title { display: block; font-size: var(--fs-title); font-weight: 800; }
.hero-sub { display: block; font-size: var(--fs-small); opacity: .9; margin-top: 6px; }
.location-note { background: #EAF6F3; color: #0F4C46; font-size: var(--fs-small); }
.step-title { display: block; font-size: var(--fs-body); font-weight: 800; color: var(--brand); margin-bottom: 6px; }
.section-title { display: block; font-size: var(--fs-body); font-weight: 700; margin: 10px 0 8px; }
.org-choice { border: 1px solid var(--line, #D7E5E2); border-radius: 12px; padding: 10px 12px; margin-bottom: 8px; background: #fff; }
.org-choice.active { border: 2px solid var(--brand); background: #EAF6F3; }
.distance { display: block; margin-top: 4px; color: #0F4C46; font-size: var(--fs-small); font-weight: 700; }
.demo-pill { display: inline-block; padding: 3px 8px; border-radius: 999px; background: var(--brand); color: #fff; font-size: 12px; font-weight: 700; }
.code-row { display: flex; gap: 8px; align-items: center; }
.code-btn { margin-top: 0; white-space: nowrap; padding: 10px 12px; }
.btn.disabled { opacity: .6; }
.voice-result { margin: 10px 0; background: #EAF6F3; padding: 10px; border-radius: 10px; font-size: var(--fs-small); }
.loading-box { padding: 10px; color: var(--subtext); font-size: var(--fs-small); }
.title, .subtitle { display: block; }
</style>
