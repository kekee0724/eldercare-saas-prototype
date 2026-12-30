<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { api, CareTask } from '../../api/endpoints'
import { elderMode } from '../../api/elder-mode'
import { t, isDebug, mapValue, canonicalNote, setNavTitle } from '../../i18n'
import ElderToggle from '../../components/ElderToggle.vue'
import LangToggle from '../../components/LangToggle.vue'

const id = ref(2)
const task = ref<CareTask | null>(null)
const serviceNote = ref('已完成上门护理，测量生命体征并叮嘱按时用药')
const sys = ref('136')
const dia = ref('84')
const heartRate = ref('75')
const glucose = ref('5.7')
const error = ref('')
const message = ref('')
const submitting = ref(false)
const debug = isDebug()

async function load() {
  try {
    task.value = await api.careTasks(3)
      .then(list => list.find(item => item.id === id.value) || null)
  } catch (e: any) {
    error.value = t('taskRecord.loadFail')
  }
}

async function submit() {
  submitting.value = true
  error.value = ''
  message.value = ''
  try {
    const payload: Record<string, unknown> = { serviceNote: canonicalNote(serviceNote.value) }
    if (sys.value && dia.value) {
      payload.systolic = Number(sys.value)
      payload.diastolic = Number(dia.value)
    }
    if (heartRate.value) payload.heartRate = Number(heartRate.value)
    if (glucose.value) payload.glucoseValue = Number(glucose.value)
    const result = await api.submitTaskRecord(id.value, payload)
    message.value = t('taskRecord.success') + (debug ? ` [${result.status}]` : '')
  } catch (e: any) {
    error.value = t('taskRecord.fail')
  } finally {
    submitting.value = false
  }
}

onShow(() => {
  setNavTitle('nav.taskRecord')
  serviceNote.value = mapValue('notes', '已完成上门护理，测量生命体征并叮嘱按时用药')
})
onMounted(() => {
  const pages = getCurrentPages()
  const current = pages[pages.length - 1] as any
  if (current?.options?.id) id.value = Number(current.options.id)
  load()
})
</script>

<template>
  <view :class="['page-wrap', { 'elder-mode': elderMode.enabled }]">
    <LangToggle />
    <ElderToggle />
    <view class="card">
      <text class="title">{{ t('taskRecord.title') }}</text>
      <text class="subtitle">{{ t('taskRecord.taskNo', { n: id, service: task ? mapValue('services', task.serviceType) : t('common.loading') }) }}</text>

      <view class="field">
        <text class="field-label">{{ t('taskRecord.noteLabel') }}</text>
        <textarea class="textarea" v-model="serviceNote" :placeholder="t('taskRecord.notePlaceholder')" />
      </view>
      <view class="row">
        <view class="field" style="flex:1;">
          <text class="field-label">{{ t('taskRecord.systolic') }}</text>
          <input class="input" v-model="sys" type="number" />
        </view>
        <view class="field" style="flex:1;">
          <text class="field-label">{{ t('taskRecord.diastolic') }}</text>
          <input class="input" v-model="dia" type="number" />
        </view>
      </view>
      <view class="row">
        <view class="field" style="flex:1;">
          <text class="field-label">{{ t('taskRecord.heartRate') }}</text>
          <input class="input" v-model="heartRate" type="number" />
        </view>
        <view class="field" style="flex:1;">
          <text class="field-label">{{ t('taskRecord.glucose') }}</text>
          <input class="input" v-model="glucose" type="number" />
        </view>
      </view>

      <view class="btn" @click="submit">{{ submitting ? t('taskRecord.submitting') : t('taskRecord.submit') }}</view>
      <view v-if="message" class="voice-result">{{ message }}</view>
      <view v-if="error" class="error-box" style="margin-top: 12px;">{{ error }}</view>
    </view>
  </view>
</template>

<style scoped>
.voice-result { margin-top: 12px; background: #EAF6F3; padding: 12px; border-radius: 10px; }
</style>
