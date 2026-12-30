<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { api, HealthRecord } from '../../api/endpoints'
import { elderMode } from '../../api/elder-mode'
import ElderToggle from '../../components/ElderToggle.vue'

const records = ref<HealthRecord[]>([])
const loading = ref(true)
const error = ref('')
const message = ref('')
const sys = ref('')
const dia = ref('')
const types: Record<string, string> = {
  BLOOD_PRESSURE: '血压', HEART_RATE: '心率', BLOOD_GLUCOSE: '血糖'
}

function display(r: HealthRecord) {
  if (r.recordType === 'BLOOD_PRESSURE') return `${r.systolic} / ${r.diastolic} mmHg`
  if (r.recordType === 'HEART_RATE') return `${r.heartRate} 次/分`
  return `${r.glucoseValue} mmol/L`
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    records.value = await api.healthRecords(1)
  } catch (e: any) {
    error.value = e?.message || '健康数据加载失败'
  } finally {
    loading.value = false
  }
}

async function report() {
  message.value = ''
  error.value = ''
  if (!sys.value || !dia.value) {
    error.value = '请填写收缩压和舒张压'
    return
  }
  try {
    await api.reportHealth({
      elderUserId: 1, recordType: 'BLOOD_PRESSURE',
      systolic: Number(sys.value), diastolic: Number(dia.value), source: 'H5_DEMO'
    })
    message.value = '血压上报成功，已同步刷新 Redis 最新值缓存'
    sys.value = ''
    dia.value = ''
    await load()
  } catch (e: any) {
    error.value = e?.message || '血压上报失败'
  }
}

onMounted(load)
</script>

<template>
  <view :class="['page-wrap', { 'elder-mode': elderMode.enabled }]">
    <ElderToggle />
    <view class="card">
      <text class="title">演示老人甲 · 健康数据</text>
      <text class="subtitle">血压 / 心率 / 血糖，数据按测量时间倒序</text>
    </view>

    <view v-if="loading" class="card loading-box">加载中...</view>
    <view v-if="error" class="card error-box">{{ error }}<view class="btn" @click="load">重新加载</view></view>

    <view v-for="r in records" :key="r.id" class="card">
      <view class="row">
        <text class="rec-type">{{ types[r.recordType] || r.recordType }}</text>
        <text class="badge">{{ r.source }}</text>
      </view>
      <text class="big-value">{{ display(r) }}</text>
      <text class="subtitle">测量时间：{{ r.measuredAt }}</text>
    </view>

    <view class="card">
      <text class="title">快捷上报血压</text>
      <view class="row">
        <view class="field" style="flex:1;">
          <text class="field-label">收缩压 (mmHg)</text>
          <input class="input" v-model="sys" type="number" placeholder="如 138" />
        </view>
        <view class="field" style="flex:1;">
          <text class="field-label">舒张压 (mmHg)</text>
          <input class="input" v-model="dia" type="number" placeholder="如 86" />
        </view>
      </view>
      <view class="btn" @click="report">提交血压测量值</view>
      <view v-if="message" class="voice-result">{{ message }}</view>
    </view>
  </view>
</template>

<style scoped>
.rec-type { font-size: var(--fs-title); font-weight: 700; }
.voice-result { margin-top: 12px; background: #EAF6F3; padding: 12px; border-radius: 10px; }
</style>
