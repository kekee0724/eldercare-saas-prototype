<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { api, ServiceOrder, STATUS_TEXT } from '../../api/endpoints'
import { elderMode } from '../../api/elder-mode'
import ElderToggle from '../../components/ElderToggle.vue'

const orders = ref<ServiceOrder[]>([])
const loading = ref(true)
const error = ref('')
const statusFilter = ref('ALL')
const statuses = ['ALL', 'PENDING', 'ACCEPTED', 'IN_SERVICE', 'COMPLETED']

async function load() {
  loading.value = true
  error.value = ''
  try {
    orders.value = await api.orders(1)
  } catch (e: any) {
    error.value = e?.message || '订单加载失败'
  } finally {
    loading.value = false
  }
}

function openDetail(id: number) {
  uni.navigateTo({ url: `/pages/family/order-detail?id=${id}` })
}

onMounted(load)
</script>

<template>
  <view :class="['page-wrap', { 'elder-mode': elderMode.enabled }]">
    <ElderToggle />
    <view class="card">
      <text class="title">服务订单列表</text>
      <scroll-view scroll-x class="filter-row">
        <view
          v-for="s in statuses" :key="s"
          :class="['filter-chip', statusFilter === s ? 'active' : '']"
          @click="statusFilter = s">
          {{ s === 'ALL' ? '全部' : STATUS_TEXT[s] }}
        </view>
      </scroll-view>
    </view>

    <view v-if="loading" class="card loading-box">加载中...</view>
    <view v-if="error" class="card error-box">{{ error }}<view class="btn" @click="load">重新加载</view></view>

    <view v-for="o in orders.filter(x => statusFilter === 'ALL' || x.status === statusFilter)" :key="o.id" class="card" @click="openDetail(o.id)">
      <view class="row">
        <text class="order-type">{{ o.serviceType }}</text>
        <text :class="['badge', o.status]">{{ STATUS_TEXT[o.status] || o.status }}</text>
      </view>
      <text class="subtitle">订单号：{{ o.orderNo }}</text>
      <text class="subtitle">服务时段：{{ o.timeSlot }}</text>
      <text class="subtitle">地址：{{ o.address }}</text>
      <text class="subtitle">点击查看订单详情 →</text>
    </view>
    <view v-if="!loading && !error && !orders.length" class="card empty-box">暂无订单</view>
  </view>
</template>

<style scoped>
.filter-row { white-space: nowrap; margin-top: 10px; }
.filter-chip {
  display: inline-block; padding: 8px 14px; margin-right: 8px;
  border: 2px solid var(--border); border-radius: 999px; font-size: var(--fs-small);
}
.filter-chip.active { background: var(--brand); color: #fff; border-color: var(--brand); }
.order-type { font-size: var(--fs-title); font-weight: 700; }
</style>
