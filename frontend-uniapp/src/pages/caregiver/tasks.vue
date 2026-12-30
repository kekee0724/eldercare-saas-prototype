<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { api, CareTask } from '../../api/endpoints'
import { requireSession, getTenantUsers } from '../../api/session'
import { elderMode } from '../../api/elder-mode'
import { t, isDebug, mapValue, setNavTitle } from '../../i18n'
import ElderToggle from '../../components/ElderToggle.vue'
import LangToggle from '../../components/LangToggle.vue'
import IdentityBar from '../../components/IdentityBar.vue'
import DemoName from '../../components/DemoName.vue'
import MedicalNote from '../../components/MedicalNote.vue'

const tasks = ref<CareTask[]>([])
const loading = ref(true)
const error = ref('')
const message = ref('')
const accepting = ref(0)
const nameMap = ref<Record<number, string>>({})
const debug = isDebug()

async function load() {
  if (!requireSession()) return
  loading.value = true
  error.value = ''
  try {
    const u = getTenantUsers()
    const [allUsers, list] = await Promise.all([
      api.users(),
      u.caregiverId ? api.careTasks(u.caregiverId) : Promise.resolve([] as CareTask[])
    ])
    const map: Record<number, string> = {}
    allUsers.forEach((x: any) => { map[x.id] = x.name })
    nameMap.value = map
    tasks.value = list
  } catch (e: any) {
    error.value = t('tasks.loadFail') + (debug ? ': ' + (e?.message || '') : '')
  } finally {
    loading.value = false
  }
}

async function accept(id: number) {
  if (accepting.value) return
  accepting.value = id
  message.value = ''
  error.value = ''
  try {
    const u = getTenantUsers()
    const fresh = await api.acceptCareTask(id, u.caregiverId || undefined)
    message.value = t('tasks.acceptSuccess', { n: id }) + (debug ? ` · ${fresh.status}` : '')
    await load()
  } catch (e: any) {
    error.value = t('tasks.acceptFail') + (debug ? ': ' + (e?.message || '') : '')
  } finally {
    accepting.value = 0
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
    <IdentityBar />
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
        <text class="title" style="margin:0">{{ t('tasks.taskNo', { n: task.id }) }} · {{ mapValue('services', task.serviceType) }}</text>
        <text :class="['badge', task.status]">{{ mapValue('statuses', task.status) }}</text>
      </view>
      <view class="subtitle">
        {{ t('tasks.elderLabel', { name: nameMap[task.elderUserId] || '' }) }}
        <DemoName :name="nameMap[task.elderUserId] || ''" />
      </view>
      <view v-if="task.serviceNote" class="subtitle">{{ t('tasks.serviceNote', { text: mapValue('notes', task.serviceNote) }) }}</view>
      <view v-if="task.systolic" class="subtitle">
        {{ t('tasks.measuredBp', {
          sys: task.systolic, dia: task.diastolic, unit: t('health.unitBp'),
          hr: task.heartRate, bpm: t('health.unitBpm')
        }) }}
        <MedicalNote />
      </view>
      <view v-if="task.status === 'ASSIGNED'" class="btn" :class="{ disabled: accepting === task.id }" @click="accept(task.id)">
        {{ accepting === task.id ? t('common.submitting') : t('tasks.accept') }}
      </view>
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
.btn.disabled { opacity: .6; }
</style>
