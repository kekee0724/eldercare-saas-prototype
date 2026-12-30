<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { api, ServiceOrder, STATUS_TEXT } from '../../api/endpoints'
import { elderMode } from '../../api/elder-mode'
import ElderToggle from '../../components/ElderToggle.vue'

const id = ref(1)
const order = ref<ServiceOrder | null>(null)
const error = ref('')
const message = ref('')
const nextStatus: Record<string, string> = { PENDING: 'ACCEPTED', ACCEPTED: 'IN_SERVICE', IN_SERVICE: 'COMPLETED' }

async function load() {
  error.value = ''
  try {
    order.value = await api.order(id.value)
  } catch (e: any) {
    error.value = e?.message || '订单详情加载失败'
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
    message.value = `状态已更新为「${STATUS_TEXT[status]}」`
  } catch (e: any) {
    error.value = e?.message || '状态流转失败'
  }
}

onMounted(() => {
  const pages = getCurrentPages()
  const current = pages[pages.length - 1] as any
  if (current?.options?.id) id.value = Number(current.options.id)
  load()
})
</script>

<template>
  <view :class="['page-wrap', { 'elder-mode': elderMode.enabled }]">
    <ElderToggle />
    <view v-if="error" class="card error-box">{{ error }}<view class="btn" @click="load">重新加载</view></view>
    <view v-if="order" class="card">
      <view class="row">
        <text class="title">订单详情</text>
        <text :class="['badge', order.status]">{{ STATUS_TEXT[order.status] || order.status }}</text>
      </view>
      <text class="subtitle">订单号：{{ order.orderNo }}</text>
      <text class="big-value">{{ order.serviceType }}</text>
      <text class="subtitle">服务时段：{{ order.timeSlot }}</text>
      <text class="subtitle">服务地址：{{ order.address }}</text>
      <text class="subtitle">家属ID：{{ order.familyUserId }} · 老人ID：{{ order.elderUserId }} · 护理员ID：{{ order.caregiverUserId || '待分配' }}</text>
      <text class="subtitle">备注：{{ order.remark || '无' }}</text>
      <text class="subtitle">创建时间：{{ order.createdAt }}</text>
      <view v-if="message" class="voice-result">{{ message }}</view>
      <view v-if="nextStatus[order.status]" class="btn" @click="advance">
        推进状态：{{ STATUS_TEXT[order.status] }} → {{ STATUS_TEXT[nextStatus[order.status]] }}
      </view>
      <view v-else class="btn secondary">订单已完成</view>
    </view>
  </view>
</template>

<style scoped>
.voice-result { margin-top: 12px; background: #EAF6F3; padding: 12px; border-radius: 10px; }
</style>
