<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { api, HealthRecord } from '../../api/endpoints'
import { request } from '../../api/request'
import { elderMode } from '../../api/elder-mode'
import { t, isDebug, mapValue, setNavTitle, voiceAnswerLocalized } from '../../i18n'
import ElderToggle from '../../components/ElderToggle.vue'
import LangToggle from '../../components/LangToggle.vue'

const loading = ref(true)
const error = ref('')
const backend = ref('')
const apiBase = ref('')
const latestBp = ref<HealthRecord | null>(null)
const orders = ref<any[]>([])
const voiceAnswer = ref('')
const voiceLoading = ref(false)
const debug = isDebug()

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [ping, bp, orderList] = await Promise.all([
      request<{ mysql: string; redis: string; mysqlVersion?: string; redisPong?: string }>('/system/ping'),
      api.latestBloodPressure(1),
      api.orders(1)
    ])
    backend.value = `MySQL ${ping.mysql} · Redis ${ping.redis}`
      + (debug && ping.mysqlVersion ? ` (${ping.mysqlVersion})` : '')
      + (debug && ping.redisPong ? ` (${ping.redisPong})` : '')
    apiBase.value = 'API ' + (typeof window !== 'undefined' ? window.location.origin : '')
    latestBp.value = bp
    orders.value = orderList
  } catch (e: any) {
    console.error('[H5 home load]', e)
    error.value = t('home.loadError') + (debug ? ': ' + (e?.message || e) : '')
  } finally {
    loading.value = false
  }
}

async function askVoice() {
  voiceLoading.value = true
  voiceAnswer.value = ''
  try {
    const res = await api.voiceQuery(t('voice.query'), 1)
    voiceAnswer.value = voiceAnswerLocalized(res.answer, latestBp.value)
  } catch (e: any) {
    voiceAnswer.value = t('home.voiceFail')
  } finally {
    voiceLoading.value = false
  }
}

function navigate(url: string) {
  uni.navigateTo({ url })
}

onShow(() => setNavTitle('nav.home'))
onMounted(load)
</script>

<template>
  <view :class="['page-wrap', { 'elder-mode': elderMode.enabled }]">
    <LangToggle />
    <view class="hero">
      <text class="hero-title">{{ t('home.heroTitle') }}</text>
      <text class="hero-sub">{{ t('home.heroSub') }}</text>
    </view>

    <ElderToggle />

    <view v-if="loading" class="card loading-box">{{ t('common.connecting') }}</view>
    <view v-if="error" class="card error-box">
      <text>{{ error }}</text>
      <view class="btn" @click="load">{{ t('common.retry') }}</view>
    </view>

    <block v-if="!loading && !error">
      <view class="card">
        <view class="row">
          <text class="title">{{ t('home.serviceStatus') }}</text>
          <text class="badge">{{ t('home.connected') }}</text>
        </view>
        <view v-if="debug" class="subtitle">{{ backend }} · {{ apiBase }}</view>
      </view>

      <view class="card">
        <text class="title">{{ t('home.latestBp') }}</text>
        <view class="row" style="margin-top: 8px;">
          <text class="big-value">{{ latestBp?.systolic }} / {{ latestBp?.diastolic }}</text>
          <text class="subtitle">{{ t('home.unitBp') }}</text>
        </view>
        <text class="subtitle">{{ t('home.measuredAt') }}{{ latestBp?.measuredAt }}</text>
        <text v-if="debug" class="subtitle">{{ t('home.source') }}{{ latestBp?.source }}</text>
        <view class="btn secondary" @click="askVoice">{{ voiceLoading ? t('home.asking') : t('home.askVoice') }}</view>
        <view v-if="voiceAnswer" class="voice-result">{{ t('home.voicePrefix') }}{{ voiceAnswer }}</view>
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

      <view class="card" style="margin-top: 16px;">
        <text class="title">{{ t('home.latestOrders') }}</text>
        <view v-for="o in orders.slice(0, 2)" :key="o.id" class="order-mini">
          <view class="row">
            <text>{{ mapValue('services', o.serviceType) }}</text>
            <text :class="['badge', o.status]">{{ mapValue('statuses', o.status) }}</text>
          </view>
          <text class="subtitle">{{ o.timeSlot }}</text>
          <text v-if="debug" class="subtitle">{{ o.orderNo }}</text>
        </view>
      </view>
    </block>
  </view>
</template>

<style scoped>
.hero {
  background: linear-gradient(135deg, #1E6F67, #0F4C46);
  color: #fff; border-radius: 16px; padding: 22px 18px; margin-bottom: 16px;
}
.hero-title { display: block; font-size: var(--fs-title); font-weight: 800; }
.hero-sub { display: block; font-size: var(--fs-small); opacity: .88; margin-top: 6px; }
.section-title { display: block; font-size: var(--fs-body); font-weight: 700; margin: 16px 0 8px; color: var(--brand); }
.voice-result {
  margin-top: 12px; background: #EAF6F3; border-left: 6px solid var(--brand);
  padding: 12px; border-radius: 8px; font-size: var(--fs-body); line-height: 1.6;
}
.order-mini { padding: 10px 0; border-top: 1px solid var(--border); }
.order-mini:first-of-type { border-top: none; }
</style>
