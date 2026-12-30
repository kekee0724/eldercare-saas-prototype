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

const orders = ref<ServiceOrder[]>([])
const loading = ref(true)
const error = ref('')
const statusFilter = ref('ALL')
const statuses = ['ALL', 'PENDING', 'ACCEPTED', 'IN_SERVICE', 'COMPLETED']
const debug = isDebug()

async function load() {
  if (!requireSession()) return
  loading.value = true
  error.value = ''
  try {
    const u = getTenantUsers()
    orders.value = u.empty ? [] : await api.orders(u.elderId)
  } catch (e: any) {
    error.value = t('orders.loadFail') + (debug ? ': ' + (e?.message || '') : '')
  } finally {
    loading.value = false
  }
}

function openDetail(id: number) {
  uni.navigateTo({ url: `/pages/family/order-detail?id=${id}` })
}

onShow(() => setNavTitle('nav.orders'))
onMounted(load)
</script>

<template>
  <view :class="['page-wrap', { 'elder-mode': elderMode.enabled }]">
    <LangToggle />
    <IdentityBar />
    <ElderToggle />
    <view class="card">
      <text class="title">{{ t('orders.title') }}</text>
      <scroll-view scroll-x class="filter-row">
        <view
          v-for="s in statuses" :key="s"
          :class="['filter-chip', statusFilter === s ? 'active' : '']"
          @click="statusFilter = s">
          {{ s === 'ALL' ? t('orders.all') : mapValue('statuses', s) }}
        </view>
      </scroll-view>
    </view>

    <view v-if="loading" class="card loading-box">{{ t('common.loading') }}</view>
    <view v-if="error" class="card error-box">{{ error }}<view class="btn" @click="load">{{ t('common.reload') }}</view></view>

    <view v-for="o in orders.filter(x => statusFilter === 'ALL' || x.status === statusFilter)" :key="o.id" class="card" @click="openDetail(o.id)">
      <view class="row">
        <text class="order-type">{{ mapValue('services', o.serviceType) }}</text>
        <text :class="['badge', o.status]">{{ mapValue('statuses', o.status) }}</text>
      </view>
      <text class="subtitle">{{ t('orders.orderNo', { no: o.orderNo }) }}</text>
      <text class="subtitle">{{ t('orders.timeSlot', { slot: o.timeSlot }) }}</text>
      <text class="subtitle">{{ t('orders.address', { addr: mapValue('addresses', o.address) }) }}</text>
      <text class="subtitle">{{ t('orders.viewDetail') }} →</text>
    </view>
    <view v-if="!loading && !error && !orders.length" class="card empty-box">{{ t('orders.empty') }}</view>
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
