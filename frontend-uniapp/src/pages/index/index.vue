<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { api, HealthRecord } from '../../api/endpoints'
import { getSession, setPendingAction, getTenantUsers, type PendingAction } from '../../api/session'
import { elderMode } from '../../api/elder-mode'
import { getThemeMode, setThemeMode, type ThemeMode } from '../../api/theme'
import { t, locale, isDebug, mapValue, setNavTitle, voiceAnswerLocalized } from '../../i18n'
import BrowseHome from '../../components/BrowseHome.vue'
import ElderToggle from '../../components/ElderToggle.vue'
import LangToggle from '../../components/LangToggle.vue'
import IdentityBar from '../../components/IdentityBar.vue'
import DemoName from '../../components/DemoName.vue'
import MedicalNote from '../../components/MedicalNote.vue'
import {
  CURRENT_APP_VERSION,
  detectAppRuntime,
  fetchLatestVersion,
  fetchVersionHistory,
  rememberUpdateLater
} from '../../api/app-version'

const appUpdateRuntime = detectAppRuntime()
const themeMode = ref<ThemeMode>(getThemeMode())
function chooseTheme(mode: ThemeMode) {
  themeMode.value = mode
  setThemeMode(mode)
}

const signedIn = ref(false)
const loading = ref(true)
const error = ref('')
const checked = ref(false)
const latestBp = ref<HealthRecord | null>(null)
const orders = ref<any[]>([])
const voiceAnswer = ref('')
const voiceDisclaimer = ref('')
const voiceTitle = ref('')
const voiceLoading = ref(false)
const elderName = ref('')
const debug = isDebug()
const users = ref(getTenantUsers())

async function load() {
  signedIn.value = !!getSession()
  if (!signedIn.value) return
  loading.value = true
  error.value = ''
  checked.value = false
  try {
    users.value = getTenantUsers()
    elderName.value = users.value.elderName
    if (users.value.empty) {
      latestBp.value = null
      orders.value = []
      checked.value = true
      return
    }
    const [ping, bp, orderList] = await Promise.all([
      requestPing(),
      api.latestBloodPressure(users.value.elderId),
      api.orders(users.value.elderId)
    ])
    checked.value = ping
    latestBp.value = bp
    orders.value = orderList
  } catch (e: any) {
    console.error('[H5 home load]', e)
    error.value = t('home.loadError') + (debug ? ': ' + (e?.message || e) : '')
  } finally {
    loading.value = false
  }
}

// 健康检查真实返回才认为「演示服务正常」，不凭空标注已连接
async function requestPing(): Promise<boolean> {
  const { rawRequest } = await import('../../api/http')
  const res = await rawRequest<{ mysql: string; redis: string }>('/system/ping')
  return res.statusCode === 200 && res.body?.code === 0 && res.body?.data?.mysql === 'UP'
}

function requestFeature(action: Exclude<PendingAction, null>, labelKey: string) {
  const feature = t(labelKey)
  uni.showModal({
    title: t('browse.promptTitle'),
    content: action === 'home' ? t('browse.promptSignInBody') : t('browse.promptBody', { feature }),
    showCancel: true,
    cancelText: t('browse.keepBrowsing'),
    confirmText: t('browse.goSignIn'),
    success: (res) => {
      if (res.confirm) {
        setPendingAction(action)
        uni.reLaunch({ url: '/pages/tenant/phone' })
      }
    }
  })
}

async function askVoice(kind: 'bp' | 'summary' = 'bp') {
  if (voiceLoading.value || !signedIn.value || users.value.empty) return
  voiceLoading.value = true
  voiceAnswer.value = ''
  voiceDisclaimer.value = ''
  voiceTitle.value = kind === 'summary' ? t('home.askSummary') : t('home.voicePrefix')
  try {
    // 后端 DeepSeek 负责意图理解与回答组织（不可用时降级关键词规则引擎）；统一发中文查询词，再由前端按当前语言本地化展示
    const res = await api.voiceQuery(kind === 'summary' ? t('voice.summaryQuery') : t('voice.query'), users.value.elderId)
    voiceAnswer.value = voiceAnswerLocalized(res.answer, latestBp.value)
    voiceDisclaimer.value = locale.value === 'zh' ? (res.disclaimer || t('home.aiNote')).replace('数据库真实演示记录', '数据库记录') : t('home.aiNote')
  } catch (e: any) {
    voiceAnswer.value = t('home.voiceFail')
    voiceDisclaimer.value = t('home.aiNote')
  } finally {
    voiceLoading.value = false
  }
}

function navigate(url: string) {
  uni.navigateTo({ url })
}

async function manualCheckUpdate() {
  if (!appUpdateRuntime) return
  const info = await fetchLatestVersion()
  if (!info) {
    uni.showToast({ title: t('common.updateOffline'), icon: 'none' })
    return
  }
  if (!info.hasUpdate) {
    uni.showToast({ title: t('common.upToDate'), icon: 'none' })
    return
  }
  uni.showModal({
    title: locale.value === 'zh' ? '有新版本可用' : 'New Version Available',
    content: `${t('common.currentVersion')} ${CURRENT_APP_VERSION} → ${info.latestVersion}\n\n${info.changelog}`,
    showCancel: !info.forceUpdate,
    cancelText: t('common.cancel'),
    confirmText: locale.value === 'zh' ? '去下载' : 'Download',
    success: (res) => {
      if (res.confirm) {
        // #ifdef APP-PLUS
        plus.runtime.openWeb(info.downloadUrl)
        // #endif
        // #ifndef APP-PLUS
        uni.setClipboardData({ data: info.downloadUrl })
        // #endif
      } else if (info.forceUpdate) {
        uni.showToast({ title: t('common.updateOffline'), icon: 'none' })
      } else {
        rememberUpdateLater()
      }
    }
  })
}

async function openVersionHistory() {
  const history = await fetchVersionHistory()
  if (!history.length) {
    uni.showToast({ title: t('common.updateOffline'), icon: 'none' })
    return
  }
  const lines = history.map((v) => `${v.latestVersion} · ${v.releaseDate}${v.forceUpdate ? (locale.value === 'zh' ? ' · 强制更新' : ' · Required') : ''}\n${v.changelog}`)
  uni.showModal({
    title: t('common.versionHistory'),
    content: lines.join('\n\n'),
    showCancel: false,
    confirmText: t('common.submit')
  })
}

onShow(() => {
  signedIn.value = !!getSession()
  if (!signedIn.value) {
    uni.setNavigationBarTitle({ title: locale.value === 'zh' ? '安伴服务 · 公开浏览' : 'Anban Service · Browse' })
    return
  }
  setNavTitle('nav.home')
  load()
  const pages = getCurrentPages()
  const current = pages[pages.length - 1] as any
  if (current?.options?.voice === '1') askVoice('bp')
})
onMounted(load)
</script>

<template>
  <view :class="['page-wrap', { 'elder-mode': elderMode.enabled }]">
    <LangToggle />
    <IdentityBar v-if="signedIn" />
    <ElderToggle />
    <BrowseHome v-if="!signedIn" @request="requestFeature" />
    <view v-if="signedIn" class="hero">
      <view class="brand-row">
        <image class="brand-icon" src="/static/anban-service-icon.png" mode="aspectFit" />
        <view class="brand-text">
          <text class="hero-title">{{ t('home.heroTitle') }}</text>
          <text class="hero-sub">{{ t('home.heroSub') }}</text>
        </view>
      </view>
      <text class="hero-demo">{{ t('common.demoNotice') }}</text>
    </view>

    <view v-if="signedIn && loading" class="card loading-box">{{ t('common.connecting') }}</view>
    <view v-if="signedIn && error" class="card error-box">
      <text>{{ error }}</text>
      <view class="btn" @click="load">{{ t('common.retry') }}</view>
    </view>

    <block v-else-if="signedIn && !loading && !error">
      <view v-if="checked" class="card">
        <view class="row">
          <text class="title" style="margin:0">{{ t('home.serviceStatus') }}</text>
          <text class="badge">{{ t('home.connected') }}</text>
        </view>
      </view>

      <view class="card family-call-note">
        <text>{{ t('home.familyCallNote') }}</text>
      </view>

      <view v-if="users.empty" class="card empty-box">
        {{ locale === 'zh' ? '当前机构暂无长辈档案，可切换机构继续体验。' : 'No senior profiles in this organisation. Switch organisations to continue.' }}
      </view>

      <block v-else>
        <view class="card">
          <view class="row">
            <text class="title" style="margin:0">{{ t('home.latestBp') }}</text>
            <DemoName :name="elderName" />
          </view>
          <view class="row" style="margin-top: 8px;">
            <text class="big-value">{{ latestBp?.systolic ?? '--' }} / {{ latestBp?.diastolic ?? '--' }}</text>
            <text class="subtitle">{{ t('home.unitBp') }}</text>
          </view>
          <text class="subtitle">{{ t('home.measuredAt') }}{{ latestBp?.measuredAt || '--' }}</text>
          <MedicalNote />
          <view class="ai-actions">
            <view class="btn ai-btn" @click="askVoice('bp')">{{ voiceLoading ? t('home.asking') : t('home.askVoice') }}</view>
            <view class="btn ai-btn alt" @click="askVoice('summary')">{{ voiceLoading ? t('home.asking') : t('home.askSummary') }}</view>
          </view>
          <view v-if="voiceAnswer" class="voice-result">
            <text class="ai-card-title">{{ voiceTitle }}</text>
            <text class="ai-answer">{{ voiceAnswer }}</text>
            <text class="ai-note">{{ voiceDisclaimer }}</text>
            <MedicalNote />
          </view>
        </view>

        <text class="section-title">{{ t('home.familySection') }}</text>
        <view class="grid">
          <view class="btn" @click="navigate('/pages/family/appointment')">{{ t('home.serviceBooking') }}</view>
          <view class="btn secondary" @click="navigate('/pages/family/orders')">{{ t('home.orderList') }}</view>
          <view class="btn secondary" @click="navigate('/pages/family/health')">{{ t('home.healthData') }}</view>
          <view class="btn secondary" @click="navigate('/pages/family/orders')">{{ t('home.orderDetailBtn') }}</view>
        </view>

        <text class="section-title">{{ t('home.caregiverSection') }}</text>
        <view class="btn accent" @click="navigate('/pages/caregiver/tasks')">{{ t('home.taskList', { n: orders.length }) }}</view>

        <text class="section-title">{{ t('common.themeTitle') }}</text>
        <view class="grid theme-grid">
          <view v-for="m in (['system','light','dark'] as ThemeMode[])" :key="m"
                :class="['btn', 'secondary', { active: themeMode === m }]"
                @click="chooseTheme(m)">
            {{ m === 'system' ? t('common.themeSystem') : m === 'light' ? t('common.themeLight') : t('common.themeDark') }}
          </view>
        </view>

        <text class="section-title">{{ t('common.currentVersion') }} {{ CURRENT_APP_VERSION }}</text>
        <view class="grid">
          <view v-if="appUpdateRuntime" class="btn secondary" @click="manualCheckUpdate">{{ t('common.checkUpdate') }}</view>
          <view class="btn secondary" @click="openVersionHistory">{{ t('common.versionHistory') }}</view>
        </view>

        <view class="card" style="margin-top: 16px;">
          <text class="title">{{ t('home.latestOrders') }}</text>
          <view v-for="o in orders.slice(0, 2)" :key="o.id" class="order-mini">
            <view class="row">
              <text>{{ mapValue('services', o.serviceType) }}</text>
              <text :class="['badge', o.status]">{{ mapValue('statuses', o.status) }}</text>
            </view>
            <text class="subtitle">{{ o.timeSlot }}</text>
            <text class="subtitle">{{ t('orders.orderNo', { no: o.orderNo }) }}</text>
          </view>
          <view v-if="!orders.length" class="empty-box">{{ t('common.empty') }}</view>
        </view>
      </block>
    </block>
  </view>
</template>

<style scoped>
.hero {
  background: linear-gradient(135deg, #1E6F67, #0F4C46);
  color: #fff; border-radius: 16px; padding: 22px 18px; margin-bottom: 16px;
}
.brand-row { display: flex; align-items: center; gap: 12px; }
.brand-icon { width: 52px; height: 52px; border-radius: 12px; flex-shrink: 0; }
.brand-text { display: flex; flex-direction: column; }
.hero-title { display: block; font-size: var(--fs-title); font-weight: 800; }
.hero-sub { display: block; font-size: var(--fs-small); opacity: .92; margin-top: 4px; }
.hero-demo { display: block; font-size: var(--fs-small); opacity: .78; margin-top: 10px; }
.section-title { display: block; font-size: var(--fs-body); font-weight: 700; margin: 16px 0 8px; color: var(--brand); }
.ai-actions { display: flex; gap: 10px; flex-wrap: wrap; margin-top: 12px; }
.ai-actions .btn { flex: 1 1 150px; }
.ai-btn {
  background: linear-gradient(135deg, #0F766E, #2563EB);
  border: 2px solid #0F766E; color: #fff; font-weight: 800;
}
.ai-btn.alt { background: linear-gradient(135deg, #1D4ED8, #0F766E); border-color: #1D4ED8; }
.voice-result {
  margin-top: 12px; background: #EAF6F3; border-left: 6px solid #2563EB;
  padding: 12px; border-radius: 8px; font-size: var(--fs-body); line-height: 1.6;
}
.ai-card-title { display: block; font-weight: 800; color: #1D4ED8; font-size: var(--fs-body); margin-bottom: 6px; }
.ai-answer { display: block; color: #142422; }
.ai-note {
  display: block; margin-top: 10px; padding: 8px 10px; border-radius: 6px;
  background: #EFF6FF; color: #1E40AF; font-size: var(--fs-small); line-height: 1.5;
}
.family-call-note { background: #FFF6E8; border-color: #F2D5AA; color: #92400E; font-size: var(--fs-small); line-height: 1.5; }
.order-mini { padding: 10px 0; border-top: 1px solid var(--border); }
.order-mini:first-of-type { border-top: none; }
</style>
