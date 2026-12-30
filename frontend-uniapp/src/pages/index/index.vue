<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { api, HealthRecord, STATUS_TEXT } from '../../api/endpoints'
import { request, API_BASE } from '../../api/request'
import { elderMode } from '../../api/elder-mode'
import ElderToggle from '../../components/ElderToggle.vue'

const loading = ref(true)
const error = ref('')
const backend = ref('')
const latestBp = ref<HealthRecord | null>(null)
const orders = ref<any[]>([])
const voiceAnswer = ref('')
const voiceLoading = ref(false)

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [ping, bp, orderList] = await Promise.all([
      request<{ mysql: string; redis: string }>('/system/ping'),
      api.latestBloodPressure(1),
      api.orders(1)
    ])
    backend.value = `MySQL ${ping.mysql} · Redis ${ping.redis}`
    latestBp.value = bp
    orders.value = orderList
  } catch (e: any) {
    error.value = e?.message || '后端数据加载失败'
  } finally {
    loading.value = false
  }
}

async function askVoice() {
  voiceLoading.value = true
  voiceAnswer.value = ''
  try {
    const res = await api.voiceQuery('帮我查一下上次量的血压', 1)
    voiceAnswer.value = res.answer
  } catch (e: any) {
    voiceAnswer.value = e?.message || '语音查询失败'
  } finally {
    voiceLoading.value = false
  }
}

function navigate(url: string) {
  uni.navigateTo({ url })
}

onMounted(load)
</script>

<template>
  <view :class="['page-wrap', { 'elder-mode': elderMode.enabled }]">
    <view class="hero">
      <text class="hero-title">智慧养老 · 家属与护理端</text>
      <text class="hero-sub">JD 技术栈原型 · 全部演示数据均为虚构</text>
    </view>

    <ElderToggle />

    <view v-if="loading" class="card loading-box">正在连接后端 API ...</view>
    <view v-if="error" class="card error-box">
      <text>{{ error }}</text>
      <view class="btn" @click="load">重新连接</view>
    </view>

    <block v-if="!loading && !error">
      <view class="card">
        <view class="row">
          <text class="title">后端运行状态</text>
          <text class="badge">已连接</text>
        </view>
        <text class="subtitle">{{ backend }}</text>
        <text class="subtitle">API 地址：{{ API_BASE }}</text>
      </view>

      <view class="card">
        <text class="title">演示老人甲 · 最近一次血压</text>
        <view class="row" style="margin-top: 8px;">
          <text class="big-value">{{ latestBp?.systolic }} / {{ latestBp?.diastolic }}</text>
          <text class="subtitle">mmHg</text>
        </view>
        <text class="subtitle">测量时间：{{ latestBp?.measuredAt }} · 来源：{{ latestBp?.source }}</text>
        <view class="btn secondary" @click="askVoice">{{ voiceLoading ? '查询中...' : '模拟语音查血压（调用 /api/voice/query）' }}</view>
        <view v-if="voiceAnswer" class="voice-result">播报：{{ voiceAnswer }}</view>
      </view>

      <text class="section-title">家属端</text>
      <view class="grid">
        <view class="btn" @click="navigate('/pages/family/appointment')">服务预约</view>
        <view class="btn secondary" @click="navigate('/pages/family/orders')">订单列表</view>
        <view class="btn secondary" @click="navigate('/pages/family/health')">健康数据</view>
        <view class="btn secondary" @click="navigate('/pages/family/orders')">订单详情</view>
      </view>

      <text class="section-title">护理员端</text>
      <view class="btn accent" @click="navigate('/pages/caregiver/tasks')">护理任务列表（{{ orders.length }} 笔订单）</view>

      <view class="card" style="margin-top: 16px;">
        <text class="title">最新订单</text>
        <view v-for="o in orders.slice(0, 2)" :key="o.id" class="order-mini">
          <view class="row">
            <text>{{ o.serviceType }}</text>
            <text :class="['badge', o.status]">{{ STATUS_TEXT[o.status] || o.status }}</text>
          </view>
          <text class="subtitle">{{ o.orderNo }} · {{ o.timeSlot }}</text>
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
