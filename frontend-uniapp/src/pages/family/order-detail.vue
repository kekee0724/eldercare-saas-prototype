<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { api, ServiceOrder } from '../../api/endpoints'
import { requireSession, getTenantUsers } from '../../api/session'
import { elderMode } from '../../api/elder-mode'
import { t, isDebug, mapValue, setNavTitle } from '../../i18n'
import ElderToggle from '../../components/ElderToggle.vue'
import LangToggle from '../../components/LangToggle.vue'
import IdentityBar from '../../components/IdentityBar.vue'
import DemoName from '../../components/DemoName.vue'

const id = ref(1)
const order = ref<ServiceOrder | null>(null)
const error = ref('')
const message = ref('')
const submitting = ref(false)
const nextStatus: Record<string, string> = { PENDING: 'ACCEPTED', ACCEPTED: 'IN_SERVICE', IN_SERVICE: 'COMPLETED' }
const debug = isDebug()

async function load() {
  if (!requireSession()) return
  error.value = ''
  try {
    order.value = await api.order(id.value)
  } catch (e: any) {
    error.value = t('orderDetail.loadFail') + (debug ? ': ' + (e?.message || '') : '')
  }
}

async function advance() {
  if (!order.value || submitting.value) return
  const status = nextStatus[order.value.status]
  if (!status) return
  submitting.value = true
  message.value = ''
  error.value = ''
  try {
    const fresh = await api.updateOrderStatus(order.value.id, {
      status,
      caregiverUserId: status === 'ACCEPTED' ? getTenantUsers().caregiverId || undefined : undefined
    })
    order.value = fresh
    message.value = t('orderDetail.updateSuccess', { status: mapValue('statuses', fresh.status) })
  } catch (e: any) {
    error.value = t('orderDetail.flowFail') + (debug ? ': ' + (e?.message || '') : '')
  } finally {
    submitting.value = false
  }
}

function personName(role: string, fallbackId?: number) {
  const u = getTenantUsers()
  if (role === 'ELDER') return u.elderName || String(fallbackId || '')
  if (role === 'FAMILY') return u.familyName || String(fallbackId || '')
  if (role === 'CAREGIVER') return u.caregiverName || (fallbackId ? `护理员 ${fallbackId}` : '')
  return String(fallbackId || '')
}

onShow(() => setNavTitle('nav.orderDetail'))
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
    <view v-if="error" class="card error-box">{{ error }}<view class="btn" @click="load">{{ t('common.reload') }}</view></view>
    <view v-if="order" class="card">
      <view class="row">
        <text class="title" style="margin:0">{{ t('orderDetail.title') }}</text>
        <text :class="['badge', order.status]">{{ mapValue('statuses', order.status) }}</text>
      </view>
      <text class="subtitle">{{ t('orderDetail.orderNo', { no: order.orderNo }) }}</text>
      <text class="big-value">{{ mapValue('services', order.serviceType) }}</text>
      <text class="subtitle">{{ t('orderDetail.serviceSlot', { slot: order.timeSlot }) }}</text>
      <text class="subtitle">{{ t('orderDetail.serviceAddress', { addr: mapValue('addresses', order.address) }) }}</text>
      <view class="people-row">
        <text class="subtitle">{{ t('orderDetail.people', {
          family: personName('FAMILY', order.familyUserId),
          elder: personName('ELDER', order.elderUserId),
          caregiver: order.caregiverUserId ? personName('CAREGIVER', order.caregiverUserId) : t('orderDetail.unassigned')
        }) }}</text>
        <DemoName :name="personName('ELDER', order.elderUserId)" />
      </view>
      <text class="subtitle">{{ t('orderDetail.remark', { text: mapValue('notes', order.remark) || t('orderDetail.noRemark') }) }}</text>
      <text class="subtitle">{{ t('orderDetail.createdAt', { time: order.createdAt }) }}</text>
      <view v-if="message" class="voice-result">{{ message }}</view>
      <view v-if="nextStatus[order.status]" class="btn" :class="{ disabled: submitting }" @click="advance">
        {{ submitting ? t('common.submitting') : t('orderDetail.advance', { from: mapValue('statuses', order.status), to: mapValue('statuses', nextStatus[order.status]) }) }}
      </view>
      <view v-else class="btn secondary">{{ t('orderDetail.completed') }}</view>
    </view>
  </view>
</template>

<style scoped>
.voice-result { margin-top: 12px; background: #EAF6F3; padding: 12px; border-radius: 10px; }
.people-row { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; margin-top: 4px; }
.btn.disabled { opacity: .6; }
</style>
