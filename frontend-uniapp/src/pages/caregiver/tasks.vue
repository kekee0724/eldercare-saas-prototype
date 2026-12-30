<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { api, CareTask, STATUS_TEXT } from '../../api/endpoints'
import { elderMode } from '../../api/elder-mode'
import ElderToggle from '../../components/ElderToggle.vue'

const tasks = ref<CareTask[]>([])
const loading = ref(true)
const error = ref('')
const message = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    tasks.value = await api.careTasks(3)
  } catch (e: any) {
    error.value = e?.message || '护理任务加载失败'
  } finally {
    loading.value = false
  }
}

async function accept(id: number) {
  message.value = ''
  error.value = ''
  try {
    await api.acceptCareTask(id)
    message.value = `任务 #${id} 已接单`
    await load()
  } catch (e: any) {
    error.value = e?.message || '接单失败'
  }
}

function goRecord(id: number) {
  uni.navigateTo({ url: `/pages/caregiver/task-record?id=${id}` })
}

onMounted(load)
</script>

<template>
  <view :class="['page-wrap', { 'elder-mode': elderMode.enabled }]">
    <view class="hero">
      <text class="hero-title">护理员工作台</text>
      <text class="hero-sub">演示护理员丙 · 任务接单与服务记录</text>
    </view>
    <ElderToggle />

    <view v-if="message" class="card voice-result">{{ message }}</view>
    <view v-if="loading" class="card loading-box">加载中...</view>
    <view v-if="error" class="card error-box">{{ error }}<view class="btn" @click="load">重新加载</view></view>

    <view v-for="t in tasks" :key="t.id" class="card">
      <view class="row">
        <text class="title">#{{ t.id }} {{ t.serviceType }}</text>
        <text :class="['badge', t.status]">{{ STATUS_TEXT[t.status] || t.status }}</text>
      </view>
      <view class="subtitle">老人ID：{{ t.elderUserId }} · 关联订单：{{ t.orderId || '无' }}</view>
      <view class="subtitle">计划时间：{{ t.dueTime }}</view>
      <view v-if="t.serviceNote" class="subtitle">服务记录：{{ t.serviceNote }}</view>
      <view v-if="t.systolic" class="subtitle">测量血压：{{ t.systolic }}/{{ t.diastolic }} mmHg · 心率 {{ t.heartRate }}</view>
      <view v-if="t.status === 'ASSIGNED'" class="btn" @click="accept(t.id)">确认接单</view>
      <view v-else-if="t.status === 'ACCEPTED'" class="btn accent" @click="goRecord(t.id)">提交服务记录</view>
    </view>
    <view v-if="!loading && !error && !tasks.length" class="card empty-box">暂无护理任务</view>
  </view>
</template>

<style scoped>
.hero { background: linear-gradient(135deg, #E07A3F, #B95A24); color: #fff; border-radius: 16px; padding: 20px 18px; margin-bottom: 16px; }
.hero-title { display: block; font-size: var(--fs-title); font-weight: 800; }
.hero-sub { display: block; font-size: var(--fs-small); opacity: .9; margin-top: 4px; }
.voice-result { background: #EAF6F3; padding: 12px; border-radius: 10px; }
</style>
