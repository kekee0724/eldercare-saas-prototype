<script setup lang="ts">
import { ref, computed, watch } from 'vue'
import { onMounted } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import {
  publicTenants, publicPhoneBinding, sendSmsCode, phoneLogin, demoQuickLogin,
  takePendingAction, resolveLocation, formatDistanceKm,
  TenantDirectoryItem, BoundTenantItem, LocationState, DEMO_LOCATION
} from '../../api/session'
import { elderMode } from '../../api/elder-mode'
import { locale, setNavTitle } from '../../i18n'
import LangToggle from '../../components/LangToggle.vue'

const tenantId = ref('')
const tenant = ref<TenantDirectoryItem | null>(null)
const phone = ref('13800000001')
const code = ref('')
const demoCode = ref('')
const codeSent = ref(false)
const sending = ref(false)
const submitting = ref(false)
const error = ref('')
const message = ref('')
const loading = ref(true)
const loc = ref<LocationState>(DEMO_LOCATION)
const binding = ref<Awaited<ReturnType<typeof publicPhoneBinding>> | null>(null)
const selectedTenantId = ref('')
const checkingBinding = ref(false)

const tenantList = ref<TenantDirectoryItem[]>([])
const boundTenants = computed<BoundTenantItem[]>(() => binding.value?.bound ? binding.value.tenants : [])
const activeTenant = computed(() => {
  const found = boundTenants.value.find(i => i.tenantId === selectedTenantId.value)
  if (found) {
    const dir = tenantList.value.find(i => i.tenantId === found.tenantId)
    return {
      tenantId: found.tenantId,
      displayName: found.tenantName,
      communityLabel: found.communityLabel,
      tenantTypeName: found.tenantTypeName,
      demoPhone: dir?.demoPhone,
      demoCode: dir?.demoCode || '246810'
    } as TenantDirectoryItem
  }
  return tenant.value
})

async function load() {
  loading.value = true
  error.value = ''
  try {
    loc.value = await resolveLocation()
    const res = await publicTenants(undefined, loc.value)
    tenantList.value = res.items
    tenant.value = res.items.find(i => i.tenantId === tenantId.value) || null
    if (tenant.value?.demoPhone && !binding.value?.bound) phone.value = tenant.value.demoPhone
    demoCode.value = tenant.value?.demoCode || '246810'
    if (phone.value.length === 11) await checkBinding()
  } catch (e: any) {
    error.value = locale.value === 'zh' ? '机构信息加载失败，请重试' : 'Failed to load organisation'
  } finally {
    loading.value = false
  }
}

async function checkBinding() {
  if (checkingBinding.value) return
  checkingBinding.value = true
  try {
    const res = await publicPhoneBinding(phone.value.trim(), loc.value)
    binding.value = res
    if (res.bound && res.tenants.length) {
      selectedTenantId.value = res.defaultTenantId || res.tenants[0].tenantId
      codeSent.value = false
      code.value = ''
      message.value = ''
      error.value = ''
    }
  } catch (e: any) {
    binding.value = null
  } finally {
    checkingBinding.value = false
  }
}

function chooseBoundTenant(id: string) {
  selectedTenantId.value = id
  codeSent.value = false
  code.value = ''
  demoCode.value = '246810'
  error.value = ''
}

watch(phone, (val) => {
  if (val.length === 11) checkBinding()
  else { binding.value = null; selectedTenantId.value = ''; codeSent.value = false; code.value = '' }
})

async function getCode() {
  const target = activeTenant.value
  if (sending.value || !target) return
  sending.value = true
  error.value = ''
  message.value = ''
  try {
    const res = await sendSmsCode(target.tenantId, phone.value.trim())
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
  const target = activeTenant.value
  if (submitting.value || !target) return
  submitting.value = true
  error.value = ''
  try {
    await phoneLogin(target.tenantId, phone.value.trim(), code.value.trim())
    afterLogin()
  } catch (e: any) {
    error.value = e?.message || (locale.value === 'zh' ? '登录失败，请核对验证码' : 'Sign-in failed')
  } finally {
    submitting.value = false
  }
}

async function quickLogin() {
  if (submitting.value) return
  submitting.value = true
  error.value = ''
  try {
    await demoQuickLogin()
    afterLogin()
  } catch (e: any) {
    error.value = locale.value === 'zh' ? '演示快捷登录失败，请重试' : 'Demo sign-in failed'
  } finally {
    submitting.value = false
  }
}

onShow(() => setNavTitle('nav.tenantPhone'))
onMounted(() => {
  const pages = getCurrentPages()
  const current = pages[pages.length - 1] as any
  if (current?.options?.tenantId) tenantId.value = String(current.options.tenantId)
  load()
})
</script>

<template>
  <view :class="['page-wrap', { 'elder-mode': elderMode.enabled }]">
    <LangToggle />
    <view class="hero">
      <text class="hero-title">{{ locale === 'zh' ? '手机号验证码登录' : 'Phone Code Sign-in' }}</text>
      <text class="hero-sub">{{ locale === 'zh'
        ? '先输入手机号，默认最近机构（最近使用优先、距离兜底），可切换机构并查看距离'
        : 'Enter phone first; nearest organisation by recent use or distance, with distance shown' }}</text>
    </view>

    <view class="card location-note">
      <text>{{ loc.source === 'DEMO'
        ? (locale === 'zh' ? '演示位置 · 定位权限未授予，机构距离按演示坐标计算' : 'Demo location · permission denied, distances use demo coordinates')
        : (locale === 'zh' ? '设备定位已启用，机构距离按当前位置计算' : 'Device location enabled, distances use current position') }}</text>
    </view>

    <view v-if="loading" class="card loading-box">{{ locale === 'zh' ? '正在加载…' : 'Loading…' }}</view>
    <view v-if="error" class="card error-box">{{ error }}<view class="btn" @click="load">{{ locale === 'zh' ? '重新加载' : 'Retry' }}</view></view>

    <view v-if="tenant || boundTenants.length" class="card">
      <view class="field">
        <text class="field-label">{{ locale === 'zh' ? '手机号' : 'Phone' }}</text>
        <input class="input" v-model="phone" type="number" :placeholder="tenant?.demoPhone || '13800000001'" />
      </view>

      <block v-if="boundTenants.length">
        <text class="section-title">{{ locale === 'zh'
          ? `已绑定 ${binding?.tenants?.length} 家机构 · 默认 ${boundTenants.find(t => t.tenantId === selectedTenantId)?.tenantName || boundTenants[0].tenantName}`
          : `${binding?.tenants?.length} organisations bound · default ${boundTenants.find(t => t.tenantId === selectedTenantId)?.tenantName || boundTenants[0].tenantName}` }}</text>
        <view v-for="item in boundTenants" :key="item.tenantId"
          class="org-choice" :class="{ active: item.tenantId === selectedTenantId }"
          @click="chooseBoundTenant(item.tenantId)">
          <view class="row">
            <text class="title" style="margin:0">{{ item.tenantName }}</text>
            <text class="demo-pill">{{ locale === 'zh' ? '演示' : 'Demo' }}</text>
          </view>
          <text class="subtitle">{{ item.communityLabel }} · {{ item.tenantTypeName }}</text>
          <text class="distance">{{ formatDistanceKm(item.distanceKm) }} · {{ item.selectionHint }}</text>
        </view>
      </block>

      <view v-else-if="tenant" class="row">
        <text class="title" style="margin:0">{{ tenant.displayName }}</text>
        <text class="demo-pill">{{ locale === 'zh' ? '演示' : 'Demo' }}</text>
      </view>
      <text v-if="!boundTenants.length && tenant" class="subtitle">{{ locale === 'zh' ? '所属片区：' : 'Area: ' }}{{ tenant.communityLabel }} · {{ tenant.tenantTypeName }}</text>
      <text v-if="activeTenant && formatDistanceKm(activeTenant.distanceKm)" class="distance">{{ formatDistanceKm(activeTenant.distanceKm) }}</text>
    </view>

    <view v-if="activeTenant" class="card">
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
      <view class="btn" :class="{ disabled: submitting }" @click="login">
        {{ submitting ? (locale === 'zh' ? '登录中…' : 'Signing in…') : (locale === 'zh' ? '确认登录' : 'Sign in') }}
      </view>
      <view class="btn secondary" @click="quickLogin">{{ locale === 'zh' ? '改用演示快捷登录（直接进入榕安邻里照护站）' : 'Use Demo Quick Sign-in instead' }}</view>
    </view>
  </view>
</template>

<style scoped>
.hero { background: linear-gradient(135deg, #1E6F67, #0F4C46); color: #fff; border-radius: 16px; padding: 20px 18px; margin-bottom: 14px; }
.hero-title { display: block; font-size: var(--fs-title); font-weight: 800; }
.hero-sub { display: block; font-size: var(--fs-small); opacity: .9; margin-top: 6px; }
.location-note { background: #EAF6F3; color: #0F4C46; font-size: var(--fs-small); }
.section-title { display: block; font-size: var(--fs-body); font-weight: 700; margin: 10px 0 8px; }
.org-choice { border: 1px solid var(--line, #D7E5E2); border-radius: 12px; padding: 10px 12px; margin-bottom: 8px; background: #fff; }
.org-choice.active { border: 2px solid var(--brand); background: #EAF6F3; }
.distance { display: block; margin-top: 4px; color: #0F4C46; font-size: var(--fs-small); font-weight: 700; }
.demo-pill { display: inline-block; padding: 3px 8px; border-radius: 999px; background: var(--brand); color: #fff; font-size: 12px; font-weight: 700; }
.code-row { display: flex; gap: 8px; align-items: center; }
.code-btn { margin-top: 0; white-space: nowrap; padding: 10px 12px; }
.btn.disabled { opacity: .6; }
.voice-result { margin: 10px 0; background: #EAF6F3; padding: 10px; border-radius: 10px; font-size: var(--fs-small); }
.title, .subtitle { display: block; }
</style>
