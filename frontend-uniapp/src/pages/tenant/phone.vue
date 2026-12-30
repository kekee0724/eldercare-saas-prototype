<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { publicTenants, sendSmsCode, phoneLogin, demoQuickLogin, takePendingAction, TenantDirectoryItem } from '../../api/session'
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

async function load() {
  loading.value = true
  try {
    const res = await publicTenants()
    tenant.value = res.items.find(i => i.tenantId === tenantId.value) || null
    if (tenant.value?.demoPhone) phone.value = tenant.value.demoPhone
    demoCode.value = tenant.value?.demoCode || '246810'
  } catch (e: any) {
    error.value = locale.value === 'zh' ? '机构信息加载失败，请重试' : 'Failed to load organisation'
  } finally {
    loading.value = false
  }
}

async function getCode() {
  if (sending.value || !tenant.value) return
  sending.value = true
  error.value = ''
  message.value = ''
  try {
    const res = await sendSmsCode(tenant.value.tenantId, phone.value.trim())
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
  if (submitting.value || !tenant.value) return
  submitting.value = true
  error.value = ''
  try {
    await phoneLogin(tenant.value.tenantId, phone.value.trim(), code.value.trim())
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
        ? '第 3 步 / 共 3 步：身份由所选机构真实后端核验'
        : 'Step 3 of 3: Verified by the selected organisation on the live backend' }}</text>
    </view>

    <view v-if="loading" class="card loading-box">{{ locale === 'zh' ? '正在加载…' : 'Loading…' }}</view>
    <view v-if="error" class="card error-box">{{ error }}<view class="btn" @click="load">{{ locale === 'zh' ? '重新加载' : 'Retry' }}</view></view>

    <view v-if="tenant" class="card">
      <view class="row">
        <text class="title" style="margin:0">{{ tenant.displayName }}</text>
        <text class="demo-pill">{{ locale === 'zh' ? '演示' : 'Demo' }}</text>
      </view>
      <text class="subtitle">{{ locale === 'zh' ? '所属片区：' : 'Area: ' }}{{ tenant.communityLabel }} · {{ tenant.tenantTypeName }}</text>
    </view>

    <view v-if="tenant" class="card">
      <view class="field">
        <text class="field-label">{{ locale === 'zh' ? '演示手机号' : 'Demo Phone' }}</text>
        <input class="input" v-model="phone" type="number" :placeholder="tenant.demoPhone || '13800000001'" />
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
.demo-pill { display: inline-block; padding: 3px 8px; border-radius: 999px; background: var(--brand); color: #fff; font-size: 12px; font-weight: 700; }
.code-row { display: flex; gap: 8px; align-items: center; }
.code-btn { margin-top: 0; white-space: nowrap; padding: 10px 12px; }
.btn.disabled { opacity: .6; }
.voice-result { margin: 10px 0; background: #EAF6F3; padding: 10px; border-radius: 10px; font-size: var(--fs-small); }
.title, .subtitle { display: block; }
</style>
