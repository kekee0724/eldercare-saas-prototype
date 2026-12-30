<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { api, ServiceOrder } from '../../api/endpoints'
import { elderMode } from '../../api/elder-mode'
import { t, isDebug, mapValue, setNavTitle } from '../../i18n'
import ElderToggle from '../../components/ElderToggle.vue'
import LangToggle from '../../components/LangToggle.vue'

const id = ref(1)
const order = ref<ServiceOrder | null>(null)
const error = ref('')
const message = ref('')
const nextStatus: Record<string, string> = { PENDING: 'ACCEPTED', ACCEPTED: 'IN_SERVICE', IN_SERVICE: 'COMPLETED' }
const debug = isDebug()

function personName(role: string, fallbackId?: number) {
  const names: Record<string, string> = {
    ELDER: '演示老人甲', FAMILY: '演示家属乙', CAREGIVER: '演示护理员丙'
  }
  return mapValue('names', names[role]) || String(fallbackId || '')
}

async function load() {
  error.value = ''
  try {
    order.value = await api.order(id.value)
  } catch (e: any) {
    error.value = t('orderDetail.loadFail')
  }
}

async function advance() {
  if (!order.value) return
  const status = nextStatus[order.value.status]
  if (!status) return
  message.value = ''
  try {
    order.value = await api.updateOrderStatus(order.value.id, {
      status,
      caregiverUserId: status === 'ACCEPTED' ? 3 : undefined
    })
    message.value = t('orderDetail.updateSuccess', { status: mapValue('statuses', status) })
  } catch (e: any) {
    error.value = t('orderDetail.flowFail')
  }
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
    <ElderToggle />
    <view v-if="error" class="card error-box">{{ error }}<view class="btn" @click="load">{{ t('common.reload') }}</view></view>
    <view v-if="order" class="card">
      <view class="row">
        <text class="title">{{ t('orderDetail.title') }}</text>
        <text :class="['badge', order.status]">{{ mapValue('statuses', order.status) }}</text>
      </view>
      <text v-if="debug" class="subtitle">{{ t('orderDetail.orderNo', { no: order.orderNo }) }}</text>
      <text class="big-value">{{ mapValue('services', order.serviceType) }}</text>
      <text class="subtitle">{{ t('orderDetail.serviceSlot', { slot: order.timeSlot }) }}</text>
      <text class="subtitle">{{ t('orderDetail.serviceAddress', { addr: mapValue('addresses', order.address) }) }}</text>
      <text class="subtitle">{{ t('orderDetail.people', {
        family: personName('FAMILY', order.familyUserId),
        elder: personName('ELDER', order.elderUserId),
        caregiver: order.caregiverUserId ? personName('CAREGIVER', order.caregiverUserId) : t('orderDetail.unassigned')
      }) }}</text>
      <text class="subtitle">{{ t('orderDetail.remark', { text: mapValue('notes', order.remark) || t('orderDetail.noRemark') }) }}</text>
      <text class="subtitle">{{ t('orderDetail.createdAt', { time: order.createdAt }) }}</text>
      <text v-if="debug" class="subtitle">{{ order.familyUserId }} / {{ order.elderUserId }} / {{ order.caregiverUserId }}</text>
      <view v-if="message" class="voice-result">{{ message }}</view>
      <view v-if="nextStatus[order.status]" class="btn" @click="advance">
        {{ t('orderDetail.advance', { from: mapValue('statuses', order.status), to: mapValue('statuses', nextStatus[order.status]) }) }}
      </view>
      <view v-else class="btn secondary">{{ t('orderDetail.completed') }}</view>
    </view>
  </view>
</template>

<style scoped>
.voice-result { margin-top: 12px; background: #EAF6F3; padding: 12px; border-radius: 10px; }
</style>
