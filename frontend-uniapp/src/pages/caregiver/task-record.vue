<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { api, CareTask } from '../../api/endpoints'
import { requireSession, getTenantUsers } from '../../api/session'
import { elderMode } from '../../api/elder-mode'
import { t, isDebug, mapValue, canonicalNote, setNavTitle } from '../../i18n'
import ElderToggle from '../../components/ElderToggle.vue'
import LangToggle from '../../components/LangToggle.vue'
import IdentityBar from '../../components/IdentityBar.vue'
import MedicalNote from '../../components/MedicalNote.vue'

const id = ref(2)
const task = ref<CareTask | null>(null)
const serviceNote = ref('已完成上门护理，测量生命体征并叮嘱按时用药')
const sys = ref('136')
const dia = ref('84')
const heartRate = ref('75')
const glucose = ref('5.7')
const error = ref('')
const message = ref('')
const readback = ref('')
const submitting = ref(false)
const debug = isDebug()

async function load() {
  if (!requireSession()) return
  try {
    const u = getTenantUsers()
    const list = u.caregiverId ? await api.careTasks(u.caregiverId) : []
    task.value = list.find(item => item.id === id.value) || null
  } catch (e: any) {
    error.value = t('taskRecord.loadFail') + (debug ? ': ' + (e?.message || '') : '')
  }
}

async function submit() {
  if (submitting.value) return
  submitting.value = true
  error.value = ''
  message.value = ''
  readback.value = ''
  try {
    const u = getTenantUsers()
    const payload: Record<string, unknown> = { serviceNote: canonicalNote(serviceNote.value) }
    if (sys.value && dia.value) {
      payload.systolic = Number(sys.value)
      payload.diastolic = Number(dia.value)
    }
    if (heartRate.value) payload.heartRate = Number(heartRate.value)
    if (glucose.value) payload.glucoseValue = Number(glucose.value)
    const result = await api.submitTaskRecord(id.value, payload, u.caregiverId || undefined)
    // 回读任务状态
    const list = u.caregiverId ? await api.careTasks(u.caregiverId) : []
    const fresh = list.find(item => item.id === id.value)
    readback.value = t('orderDetail.updateSuccess', { status: mapValue('statuses', fresh?.status || result.status) })
    message.value = t('taskRecord.success')
  } catch (e: any) {
    // 失败保留已填写内容
    error.value = t('taskRecord.fail') + (debug ? ': ' + (e?.message || '') : '')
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
    <IdentityBar />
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

      <view class="btn" :class="{ disabled: submitting }" @click="submit">
        {{ submitting ? t('taskRecord.submitting') : t('taskRecord.submit') }}
      </view>
      <view v-if="readback" class="voice-result">{{ readback }}</view>
      <view v-if="message" class="voice-result">{{ message }}<MedicalNote /></view>
      <view v-if="error" class="error-box" style="margin-top: 12px;">{{ error }}<view class="btn" @click="submit">{{ t('common.retry') }}</view></view>
      <MedicalNote />
    </view>
  </view>
</template>

<style scoped>
.voice-result { margin-top: 12px; background: #EAF6F3; padding: 12px; border-radius: 10px; }
.btn.disabled { opacity: .6; }
</style>
