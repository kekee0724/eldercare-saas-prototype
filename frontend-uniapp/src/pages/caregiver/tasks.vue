<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { api, CareTask } from '../../api/endpoints'
import { elderMode } from '../../api/elder-mode'
import { t, isDebug, mapValue, setNavTitle } from '../../i18n'
import ElderToggle from '../../components/ElderToggle.vue'
import LangToggle from '../../components/LangToggle.vue'

const tasks = ref<CareTask[]>([])
const loading = ref(true)
const error = ref('')
const message = ref('')
const debug = isDebug()

function elderName(id: number) {
  return mapValue('names', id === 4 ? '演示老人丁' : '演示老人甲')
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    tasks.value = await api.careTasks(3)
  } catch (e: any) {
    error.value = t('tasks.loadFail')
  } finally {
    loading.value = false
  }
}

async function accept(id: number) {
  message.value = ''
  error.value = ''
  try {
    await api.acceptCareTask(id)
    message.value = t('tasks.acceptSuccess', { n: id })
    await load()
  } catch (e: any) {
    error.value = t('tasks.acceptFail')
  }
}

function goRecord(id: number) {
  uni.navigateTo({ url: `/pages/caregiver/task-record?id=${id}` })
}

onShow(() => setNavTitle('nav.tasks'))
onMounted(load)
</script>

<template>
  <view :class="['page-wrap', { 'elder-mode': elderMode.enabled }]">
    <LangToggle />
    <view class="hero">
      <text class="hero-title">{{ t('tasks.heroTitle') }}</text>
      <text class="hero-sub">{{ t('tasks.heroSub') }}</text>
    </view>
    <ElderToggle />

    <view v-if="message" class="card voice-result">{{ message }}</view>
    <view v-if="loading" class="card loading-box">{{ t('common.loading') }}</view>
    <view v-if="error" class="card error-box">{{ error }}<view class="btn" @click="load">{{ t('common.reload') }}</view></view>

    <view v-for="task in tasks" :key="task.id" class="card">
      <view class="row">
        <text class="title">{{ t('tasks.taskNo', { n: task.id }) }} · {{ mapValue('services', task.serviceType) }}</text>
        <text :class="['badge', task.status]">{{ mapValue('statuses', task.status) }}</text>
      </view>
      <view class="subtitle">{{ t('tasks.elderLabel', { name: elderName(task.elderUserId) }) }}</view>
      <view v-if="debug" class="subtitle">{{ t('tasks.orderLabel', { no: task.orderId || t('common.none') }) }} · {{ task.elderUserId }}</view>
      <view class="subtitle">{{ t('tasks.dueTime', { time: task.dueTime }) }}</view>
      <view v-if="task.serviceNote" class="subtitle">{{ t('tasks.serviceNote', { text: mapValue('notes', task.serviceNote) }) }}</view>
      <view v-if="task.systolic" class="subtitle">{{ t('tasks.measuredBp', {
        sys: task.systolic, dia: task.diastolic, unit: t('health.unitBp'),
        hr: task.heartRate, bpm: t('health.unitBpm')
      }) }}</view>
      <view v-if="task.status === 'ASSIGNED'" class="btn" @click="accept(task.id)">{{ t('tasks.accept') }}</view>
      <view v-else-if="task.status === 'ACCEPTED'" class="btn accent" @click="goRecord(task.id)">{{ t('tasks.goRecord') }}</view>
    </view>
    <view v-if="!loading && !error && !tasks.length" class="card empty-box">{{ t('tasks.empty') }}</view>
  </view>
</template>

<style scoped>
.hero { background: linear-gradient(135deg, #E07A3F, #B95A24); color: #fff; border-radius: 16px; padding: 20px 18px; margin-bottom: 16px; }
.hero-title { display: block; font-size: var(--fs-title); font-weight: 800; }
.hero-sub { display: block; font-size: var(--fs-small); opacity: .9; margin-top: 4px; }
.voice-result { background: #EAF6F3; padding: 12px; border-radius: 10px; }
</style>
