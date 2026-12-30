<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { api, Appointment } from '../../api/endpoints'
import { elderMode } from '../../api/elder-mode'
import ElderToggle from '../../components/ElderToggle.vue'

const services = ['助浴护理', '康复按摩', '上门测血压', '陪伴问诊']
const slots = ['09:00-10:00', '10:00-11:00', '14:00-15:00', '15:00-16:00']
const serviceIndex = ref(0)
const slotIndex = ref(2)
const serviceDate = ref('2026-12-31')
const address = ref('演示小区 1 号楼 101')
const remark = ref('虚构演示预约')
const requestKey = ref('')
const submitting = ref(false)
const message = ref('')
const error = ref('')
const appointments = ref<Appointment[]>([])

function newKey() {
  return 'demo-uni-' + Date.now() + '-' + Math.floor(Math.random() * 1000)
}

async function load() {
  error.value = ''
  try {
    appointments.value = await api.appointments(1)
  } catch (e: any) {
    error.value = e?.message || '预约列表加载失败'
  }
}

async function submit() {
  submitting.value = true
  message.value = ''
  error.value = ''
  try {
    const created = await api.createAppointment({
      requestKey: requestKey.value || newKey(),
      elderUserId: 1,
      familyUserId: 2,
      serviceType: services[serviceIndex.value],
      serviceDate: serviceDate.value,
      timeSlot: slots[slotIndex.value],
      address: address.value,
      remark: remark.value
    })
    message.value = `预约成功（ID ${created.id}）：${created.serviceType} ${created.serviceDate} ${created.timeSlot}`
    requestKey.value = newKey()
    await load()
  } catch (e: any) {
    error.value = e?.message || '预约提交失败'
  } finally {
    submitting.value = false
  }
}

async function cancel(id: number) {
  try {
    await api.cancelAppointment(id)
    await load()
  } catch (e: any) {
    error.value = e?.message || '取消预约失败'
  }
}

onMounted(() => {
  requestKey.value = newKey()
  load()
})
</script>

<template>
  <view :class="['page-wrap', { 'elder-mode': elderMode.enabled }]">
    <ElderToggle />
    <view class="card">
      <text class="title">家属上门服务预约</text>
      <text class="subtitle">Redis SETNX 防重复提交 · 演示数据全虚构</text>

      <view class="field">
        <text class="field-label">服务类型</text>
        <picker :range="services" :value="serviceIndex" @change="serviceIndex = Number($event.detail.value)">
          <view class="picker-box">{{ services[serviceIndex] }}</view>
        </picker>
      </view>

      <view class="field">
        <text class="field-label">服务日期</text>
        <input class="input" v-model="serviceDate" placeholder="YYYY-MM-DD" />
      </view>

      <view class="field">
        <text class="field-label">服务时段</text>
        <picker :range="slots" :value="slotIndex" @change="slotIndex = Number($event.detail.value)">
          <view class="picker-box">{{ slots[slotIndex] }}</view>
        </picker>
      </view>

      <view class="field">
        <text class="field-label">服务地址</text>
        <input class="input" v-model="address" />
      </view>

      <view class="field">
        <text class="field-label">幂等键 requestKey（重复提交同一键会被拦截）</text>
        <input class="input" v-model="requestKey" />
      </view>

      <view class="field">
        <text class="field-label">备注</text>
        <input class="input" v-model="remark" />
      </view>

      <view class="btn" @click="submit">{{ submitting ? '提交中...' : '确认预约' }}</view>
      <view v-if="message" class="voice-result">{{ message }}</view>
      <view v-if="error" class="error-box" style="margin-top: 12px;">{{ error }}</view>
    </view>

    <view class="card">
      <text class="title">已有预约（演示老人甲）</text>
      <view v-for="a in appointments" :key="a.id" class="item">
        <view class="row">
          <text>{{ a.serviceType }} · {{ a.serviceDate }} {{ a.timeSlot }}</text>
          <text class="badge">{{ a.status }}</text>
        </view>
        <text class="subtitle">{{ a.address }}</text>
        <view class="btn secondary" @click="cancel(a.id)">取消预约</view>
      </view>
      <view v-if="!appointments.length && !error" class="empty-box">暂无预约</view>
    </view>
  </view>
</template>

<style scoped>
.voice-result { margin-top: 12px; background: #EAF6F3; padding: 12px; border-radius: 10px; font-size: var(--fs-body); }
.item { padding: 12px 0; border-top: 1px solid var(--border); }
.item:first-of-type { border-top: none; }
</style>
