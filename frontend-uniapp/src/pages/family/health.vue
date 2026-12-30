<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { api, HealthRecord } from '../../api/endpoints'
import { requireSession, getTenantUsers } from '../../api/session'
import { elderMode } from '../../api/elder-mode'
import { t, locale, isDebug, mapValue, setNavTitle } from '../../i18n'
import ElderToggle from '../../components/ElderToggle.vue'
import LangToggle from '../../components/LangToggle.vue'
import IdentityBar from '../../components/IdentityBar.vue'
import DemoName from '../../components/DemoName.vue'
import MedicalNote from '../../components/MedicalNote.vue'

const records = ref<HealthRecord[]>([])
const loading = ref(true)
const error = ref('')
const message = ref('')
const readback = ref('')
const sys = ref('')
const dia = ref('')
const submitting = ref(false)
const debug = isDebug()
const users = ref(getTenantUsers())

function display(r: HealthRecord) {
  if (r.recordType === 'BLOOD_PRESSURE') return `${r.systolic} / ${r.diastolic} ${t('health.unitBp')}`
  if (r.recordType === 'HEART_RATE') return `${r.heartRate} ${t('health.unitBpm')}`
  return `${r.glucoseValue} ${t('health.unitGlucose')}`
}

async function load() {
  if (!requireSession()) return
  loading.value = true
  error.value = ''
  try {
    users.value = getTenantUsers()
    records.value = users.value.empty ? [] : await api.healthRecords(users.value.elderId)
  } catch (e: any) {
    error.value = t('health.loadFail') + (debug ? ': ' + (e?.message || '') : '')
  } finally {
    loading.value = false
  }
}

async function report() {
  if (submitting.value || users.value.empty) return
  message.value = ''
  readback.value = ''
  error.value = ''
  if (!sys.value || !dia.value) {
    error.value = t('health.validation')
    return
  }
  submitting.value = true
  const sentSys = sys.value
  const sentDia = dia.value
  try {
    const created = await api.reportHealth({
      elderUserId: users.value.elderId, recordType: 'BLOOD_PRESSURE',
      systolic: Number(sentSys), diastolic: Number(sentDia), source: 'H5_DEMO'
    })
    await load()
    const confirmed = records.value.find(r => r.id === created.id)
    readback.value = `${t('health.unitBp')} ${confirmed?.systolic ?? created.systolic} / ${confirmed?.diastolic ?? created.diastolic} · ${confirmed?.measuredAt || created.measuredAt}`
    message.value = t('health.success')
    sys.value = ''
    dia.value = ''
  } catch (e: any) {
    // 失败保留已填写内容
    error.value = t('health.fail') + (debug ? ': ' + (e?.message || '') : '')
  } finally {
    submitting.value = false
  }
}

onShow(() => setNavTitle('nav.health'))
onMounted(load)
</script>

<template>
  <view :class="['page-wrap', { 'elder-mode': elderMode.enabled }]">
    <LangToggle />
    <IdentityBar />
    <ElderToggle />
    <view class="card">
      <view class="row">
        <text class="title" style="margin:0">{{ t('health.title') }}</text>
        <DemoName :name="users.elderName || ''" />
      </view>
      <text class="subtitle">{{ t('health.subtitle') }}</text>
      <MedicalNote />
    </view>

    <view v-if="loading" class="card loading-box">{{ t('common.loading') }}</view>
    <view v-if="error" class="card error-box">{{ error }}<view class="btn" @click="load">{{ t('common.reload') }}</view></view>

    <view v-for="r in records" :key="r.id" class="card">
      <view class="row">
        <text class="rec-type">{{ mapValue('recordTypes', r.recordType) }}</text>
        <text class="subtitle">{{ mapValue('sources', r.source) }}</text>
      </view>
      <text class="big-value">{{ display(r) }}</text>
      <text class="subtitle">{{ t('health.recordTime', { time: r.measuredAt }) }}</text>
      <MedicalNote />
    </view>

    <view v-if="!users.empty" class="card">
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
      <view class="btn" :class="{ disabled: submitting }" @click="report">
        {{ submitting ? t('common.submitting') : t('health.submitBp') }}
      </view>
      <view v-if="readback" class="voice-result">{{ locale === 'zh' ? '已回读记录：' : 'Read back: ' }}{{ readback }}</view>
      <view v-if="message" class="voice-result">{{ message }}<MedicalNote /></view>
      <MedicalNote />
    </view>
  </view>
</template>

<style scoped>
.rec-type { font-size: var(--fs-title); font-weight: 700; }
.voice-result { margin-top: 12px; background: #EAF6F3; padding: 12px; border-radius: 10px; }
.btn.disabled { opacity: .6; }
</style>
