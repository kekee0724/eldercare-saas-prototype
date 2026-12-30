<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { api, HealthRecord } from '../../api/endpoints'
import { elderMode } from '../../api/elder-mode'
import { t, isDebug, mapValue, setNavTitle } from '../../i18n'
import ElderToggle from '../../components/ElderToggle.vue'
import LangToggle from '../../components/LangToggle.vue'

const records = ref<HealthRecord[]>([])
const loading = ref(true)
const error = ref('')
const message = ref('')
const sys = ref('')
const dia = ref('')
const debug = isDebug()

function display(r: HealthRecord) {
  if (r.recordType === 'BLOOD_PRESSURE') return `${r.systolic} / ${r.diastolic} ${t('health.unitBp')}`
  if (r.recordType === 'HEART_RATE') return `${r.heartRate} ${t('health.unitBpm')}`
  return `${r.glucoseValue} ${t('health.unitGlucose')}`
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    records.value = await api.healthRecords(1)
  } catch (e: any) {
    error.value = t('health.loadFail')
  } finally {
    loading.value = false
  }
}

async function report() {
  message.value = ''
  error.value = ''
  if (!sys.value || !dia.value) {
    error.value = t('health.validation')
    return
  }
  try {
    await api.reportHealth({
      elderUserId: 1, recordType: 'BLOOD_PRESSURE',
      systolic: Number(sys.value), diastolic: Number(dia.value), source: 'H5_DEMO'
    })
    message.value = t('health.success')
    sys.value = ''
    dia.value = ''
    await load()
  } catch (e: any) {
    error.value = t('health.fail')
  }
}

onShow(() => setNavTitle('nav.health'))
onMounted(load)
</script>

<template>
  <view :class="['page-wrap', { 'elder-mode': elderMode.enabled }]">
    <LangToggle />
    <ElderToggle />
    <view class="card">
      <text class="title">{{ t('health.title') }}</text>
      <text class="subtitle">{{ t('health.subtitle') }}</text>
    </view>

    <view v-if="loading" class="card loading-box">{{ t('common.loading') }}</view>
    <view v-if="error" class="card error-box">{{ error }}<view class="btn" @click="load">{{ t('common.reload') }}</view></view>

    <view v-for="r in records" :key="r.id" class="card">
      <view class="row">
        <text class="rec-type">{{ mapValue('recordTypes', r.recordType) }}</text>
        <text v-if="debug" class="badge">{{ r.source }}</text>
        <text v-else class="subtitle">{{ mapValue('sources', r.source) }}</text>
      </view>
      <text class="big-value">{{ display(r) }}</text>
      <text class="subtitle">{{ t('health.recordTime', { time: r.measuredAt }) }}</text>
    </view>

    <view class="card">
      <text class="title">{{ t('health.quickReport') }}</text>
      <view class="row">
        <view class="field" style="flex:1;">
          <text class="field-label">{{ t('health.systolic') }}</text>
          <input class="input" v-model="sys" type="number" :placeholder="t('health.systolicPlaceholder')" />
        </view>
        <view class="field" style="flex:1;">
          <text class="field-label">{{ t('health.diastolic') }}</text>
          <input class="input" v-model="dia" type="number" :placeholder="t('health.diastolicPlaceholder')" />
        </view>
      </view>
      <view class="btn" @click="report">{{ t('health.submitBp') }}</view>
      <view v-if="message" class="voice-result">{{ message }}</view>
    </view>
  </view>
</template>

<style scoped>
.rec-type { font-size: var(--fs-title); font-weight: 700; }
.voice-result { margin-top: 12px; background: #EAF6F3; padding: 12px; border-radius: 10px; }
</style>
