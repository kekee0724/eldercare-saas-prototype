<script setup lang="ts">
import { ref, onMounted, computed } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { api, Appointment } from '../../api/endpoints'
import { elderMode } from '../../api/elder-mode'
import { t, isDebug, mapValue, setNavTitle } from '../../i18n'
import ElderToggle from '../../components/ElderToggle.vue'
import LangToggle from '../../components/LangToggle.vue'

const services = computed(() => ['助浴护理', '康复按摩', '上门测血压', '陪伴问诊'].map(s => mapValue('services', s)))
const rawServices = ['助浴护理', '康复按摩', '上门测血压', '陪伴问诊']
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
const debug = isDebug()

function newKey() {
  return 'demo-uni-' + Date.now() + '-' + Math.floor(Math.random() * 1000)
}

function localAddress(addr: string) {
  return mapValue('addresses', addr)
}

async function load() {
  error.value = ''
  try {
    appointments.value = await api.appointments(1)
  } catch (e: any) {
    error.value = t('appointment.loadFail')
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
      serviceType: rawServices[serviceIndex.value],
      serviceDate: serviceDate.value,
      timeSlot: slots[slotIndex.value],
      address: address.value,
      remark: remark.value
    })
    message.value = t('appointment.submitSuccess', {
      service: mapValue('services', created.serviceType),
      date: created.serviceDate,
      slot: created.timeSlot
    }) + (debug ? ` (ID ${created.id})` : '')
    requestKey.value = newKey()
    await load()
  } catch (e: any) {
    error.value = t('appointment.submitFail')
  } finally {
    submitting.value = false
  }
}

async function cancel(id: number) {
  try {
    await api.cancelAppointment(id)
    await load()
  } catch (e: any) {
    error.value = t('appointment.cancelFail')
  }
}

onShow(() => {
  setNavTitle('nav.appointment')
  address.value = mapValue('addresses', '演示小区 1 号楼 101')
  remark.value = mapValue('notes', '虚构演示预约')
})
onMounted(() => {
  requestKey.value = newKey()
  load()
})
</script>

<template>
  <view :class="['page-wrap', { 'elder-mode': elderMode.enabled }]">
    <LangToggle />
    <ElderToggle />
    <view class="card">
      <text class="title">{{ t('appointment.title') }}</text>
      <text class="subtitle">{{ t('appointment.subtitle') }}</text>

      <view class="field">
        <text class="field-label">{{ t('appointment.serviceType') }}</text>
        <picker :range="services" :value="serviceIndex" @change="serviceIndex = Number($event.detail.value)">
          <view class="picker-box">{{ services[serviceIndex] }}</view>
        </picker>
      </view>

      <view class="field">
        <text class="field-label">{{ t('appointment.serviceDate') }}</text>
        <input class="input" v-model="serviceDate" :placeholder="t('appointment.datePlaceholder')" />
      </view>

      <view class="field">
        <text class="field-label">{{ t('appointment.serviceSlot') }}</text>
        <picker :range="slots" :value="slotIndex" @change="slotIndex = Number($event.detail.value)">
          <view class="picker-box">{{ slots[slotIndex] }}</view>
        </picker>
      </view>

      <view class="field">
        <text class="field-label">{{ t('appointment.address') }}</text>
        <input class="input" v-model="address" />
      </view>

      <view v-if="debug" class="field">
        <text class="field-label">{{ t('appointment.idempotencyKey') }}</text>
        <input class="input" v-model="requestKey" />
      </view>

      <view class="field">
        <text class="field-label">{{ t('appointment.remark') }}</text>
        <input class="input" v-model="remark" />
      </view>

      <view class="btn" @click="submit">{{ submitting ? t('common.submitting') : t('appointment.confirmSubmit') }}</view>
      <view v-if="message" class="voice-result">{{ message }}</view>
      <view v-if="error" class="error-box" style="margin-top: 12px;">{{ error }}</view>
    </view>

    <view class="card">
      <text class="title">{{ t('appointment.existing') }}</text>
      <view v-for="a in appointments" :key="a.id" class="item">
        <view class="row">
          <text>{{ mapValue('services', a.serviceType) }} · {{ a.serviceDate }} {{ a.timeSlot }}</text>
          <text class="badge">{{ mapValue('statuses', a.status) }}</text>
        </view>
        <text class="subtitle">{{ localAddress(a.address) }}</text>
        <text v-if="debug" class="subtitle">{{ a.requestKey }} · {{ a.status }}</text>
        <view class="btn secondary" @click="cancel(a.id)">{{ t('appointment.cancelBooking') }}</view>
      </view>
      <view v-if="!appointments.length && !error" class="empty-box">{{ t('appointment.empty') }}</view>
    </view>
  </view>
</template>

<style scoped>
.voice-result { margin-top: 12px; background: #EAF6F3; padding: 12px; border-radius: 10px; font-size: var(--fs-body); }
.item { padding: 12px 0; border-top: 1px solid var(--border); }
.item:first-of-type { border-top: none; }
</style>
