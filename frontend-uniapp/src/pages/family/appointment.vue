<script setup lang="ts">
import { ref, onMounted, computed } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { api, Appointment } from '../../api/endpoints'
import {
  requireSession, getTenantUsers, authenticatedPhoneBinding, resolveLocation,
  formatDistanceKm, BoundTenantItem, LocationState, DEMO_LOCATION
} from '../../api/session'
import { elderMode } from '../../api/elder-mode'
import { t, locale, isDebug, mapValue, setNavTitle } from '../../i18n'
import ElderToggle from '../../components/ElderToggle.vue'
import LangToggle from '../../components/LangToggle.vue'
import IdentityBar from '../../components/IdentityBar.vue'
import DemoName from '../../components/DemoName.vue'
import MedicalNote from '../../components/MedicalNote.vue'

const services = computed(() => ['助浴护理', '康复按摩', '上门测血压', '陪伴问诊'].map(s => mapValue('services', s)))
const rawServices = ['助浴护理', '康复按摩', '上门测血压', '陪伴问诊']
const slots = ['09:00-10:00', '10:00-11:00', '14:00-15:00', '15:00-16:00']
const mode = ref<'BOOKING' | 'ORDER'>('BOOKING')
const orderTenants = ref<BoundTenantItem[]>([])
const orderTenantIndex = ref(0)
const loc = ref<LocationState>(DEMO_LOCATION)
const orderTenantNames = computed(() => orderTenants.value.map(x => {
  const dist = formatDistanceKm(x.distanceKm)
  const flag = x.defaultTenant ? (locale.value === 'zh' ? ' · 默认' : ' · Default')
    : (x.nearestTenant ? (locale.value === 'zh' ? ' · 距离最近' : ' · Nearest') : '')
  return `${x.tenantName}${dist ? ` · ${dist}` : ''}${flag}`
}))
const selectedOrderTenant = computed(() => orderTenants.value[orderTenantIndex.value])
const serviceIndex = ref(0)
const slotIndex = ref(2)
const serviceDate = ref('2026-12-31')
const address = ref('榕安社区 1 号楼 101')
const remark = ref('')
const requestKey = ref('')
const submitting = ref(false)
const loading = ref(false)
const message = ref('')
const error = ref('')
const readback = ref('')
const appointments = ref<Appointment[]>([])
const debug = isDebug()
const users = ref(getTenantUsers())

function newKey() {
  return 'demo-uni-' + Date.now() + '-' + Math.floor(Math.random() * 1000)
}

function onOrderTenantChange(e: any) {
  orderTenantIndex.value = Number(e.detail.value)
  const target = selectedOrderTenant.value
  if (target) {
    address.value = target.tenantId === 'T-DEMO-002' ? '松和院区 1 号楼 101' : '榕安社区 1 号楼 101'
  }
}

async function load() {
  if (!requireSession()) return
  loading.value = true
  error.value = ''
  try {
    users.value = getTenantUsers()
    loc.value = await resolveLocation()
    const binding = await authenticatedPhoneBinding('13800000001', loc.value)
    orderTenants.value = binding.bound ? binding.tenants.filter(x => x.familyUserId) : []
    if (orderTenantIndex.value >= orderTenants.value.length) orderTenantIndex.value = 0
    appointments.value = users.value.empty ? [] : await api.appointments(users.value.elderId)
  } catch (e: any) {
    error.value = t('appointment.loadFail') + (debug ? ': ' + (e?.message || '') : '')
  } finally {
    loading.value = false
  }
}

async function submit() {
  if (submitting.value || users.value.empty) return
  submitting.value = true
  message.value = ''
  readback.value = ''
  error.value = ''
  const key = requestKey.value || newKey()
  try {
    if (mode.value === 'BOOKING') {
      const created = await api.createAppointment({
        requestKey: key,
        elderUserId: users.value.elderId,
        familyUserId: users.value.familyId,
        serviceType: rawServices[serviceIndex.value],
        serviceDate: serviceDate.value,
        timeSlot: slots[slotIndex.value],
        address: address.value,
        remark: remark.value || '演示预约'
      })
      // 成功后回读列表与状态，不凭空编造结果
      await load()
      const confirmed = appointments.value.find(a => a.id === created.id)
      const no = `YY-${created.id}`
      const status = mapValue('statuses', confirmed?.status || created.status)
      readback.value = t('common.bookingCreated', { no, status })
      message.value = t('appointment.submitSuccess', {
        service: mapValue('services', created.serviceType),
        date: created.serviceDate,
        slot: created.timeSlot
      })
      remark.value = ''
    } else {
      const session = requireSession()
      const target = selectedOrderTenant.value
      const created = await api.createOrder({
        elderUserId: target?.elderUserId || users.value.elderId,
        familyUserId: target?.familyUserId || users.value.familyId,
        tenantId: target?.tenantId,
        serviceType: rawServices[serviceIndex.value],
        timeSlot: `${serviceDate.value} ${slots[slotIndex.value]}`,
        address: address.value,
        remark: remark.value || '演示订单'
      })
      if (target && session && target.tenantId !== session.tenantId) {
        // 订单落在目标机构，按机构隔离，不跨机构回读
        readback.value = t('appointment.orderCreatedForTenant', {
          tenant: target.tenantName,
          no: created.orderNo || '',
          status: mapValue('statuses', created.status || 'PENDING')
        })
      } else {
        const fresh = await api.order(created.id)
        readback.value = t('common.orderCreated', {
          no: fresh.orderNo || created.orderNo,
          status: mapValue('statuses', fresh.status || created.status)
        })
      }
      message.value = t('appointment.submitSuccess', {
        service: mapValue('services', created.serviceType),
        date: serviceDate.value,
        slot: slots[slotIndex.value]
      })
      remark.value = ''
    }
    requestKey.value = newKey()
  } catch (e: any) {
    // 失败时保留全部已填写内容，不清空表单
    error.value = t('appointment.submitFail') + (debug ? ': ' + (e?.message || '') : '')
  } finally {
    submitting.value = false
  }
}

async function cancel(id: number) {
  const res = await new Promise<boolean>(resolve => {
    uni.showModal({
      title: t('common.cancelConfirmTitle'),
      content: t('common.cancelConfirmContent'),
      confirmText: t('common.confirmCancel'),
      cancelText: t('common.keepIt'),
      success: (r) => resolve(!!r.confirm),
      fail: () => resolve(false)
    })
  })
  if (!res) return
  try {
    await api.cancelAppointment(id)
    await load()
  } catch (e: any) {
    error.value = t('appointment.cancelFail') + (debug ? ': ' + (e?.message || '') : '')
  }
}

onShow(() => {
  setNavTitle('nav.appointment')
  const u = getTenantUsers()
  if (u.elderName) address.value = mapValue('addresses', u.elderName === '梁秀兰' ? '榕安社区 1 号楼 101' : '榕安社区 2 号楼 202')
  load()
})
onMounted(() => {
  requestKey.value = newKey()
  load()
})
</script>

<template>
  <view :class="['page-wrap', { 'elder-mode': elderMode.enabled }]">
    <LangToggle />
    <IdentityBar />
    <ElderToggle />
    <view class="card">
      <text class="title">{{ t('appointment.title') }}</text>
      <text class="subtitle">{{ t('appointment.subtitle') }}</text>
      <view class="mode-row">
        <view :class="['mode-chip', mode === 'BOOKING' ? 'active' : '']" @click="mode = 'BOOKING'">
          {{ locale === 'zh' ? '上门预约' : 'Book Visit' }}
        </view>
        <view :class="['mode-chip', mode === 'ORDER' ? 'active' : '']" @click="mode = 'ORDER'">
          {{ locale === 'zh' ? '服务下单' : 'Place Order' }}
        </view>
      </view>

      <view v-if="users.empty" class="empty-box">{{ locale === 'zh' ? '当前机构暂无演示长辈档案，请先切换机构。' : 'No demo profile in this organisation.' }}</view>
      <block v-else>
        <view v-if="mode === 'ORDER' && orderTenants.length" class="field">
          <text class="field-label">{{ t('appointment.orderTenant') }}</text>
          <picker :range="orderTenantNames" :value="orderTenantIndex" @change="onOrderTenantChange">
            <view class="picker-box">{{ orderTenantNames[orderTenantIndex] }}</view>
          </picker>
          <text v-if="selectedOrderTenant?.selectionHint" class="distance-line">{{ selectedOrderTenant.selectionHint }}</text>
          <text class="subtitle">{{ loc.source === 'DEMO'
            ? (locale === 'zh' ? '演示位置 · 定位权限未授予，机构距离按演示坐标计算' : 'Demo location · permission denied, distances use demo coordinates')
            : (locale === 'zh' ? '设备定位已启用，机构距离按当前位置计算' : 'Device location enabled, distances use current position') }}</text>
          <text class="subtitle">{{ t('appointment.orderTenantHint') }}</text>
        </view>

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

        <view class="field">
          <text class="field-label">{{ t('appointment.remark') }}</text>
          <input class="input" v-model="remark" />
        </view>

        <view class="btn" :class="{ disabled: submitting }" @click="submit">
          {{ submitting ? t('common.submitting') : (mode === 'BOOKING' ? t('appointment.confirmSubmit') : (locale === 'zh' ? '确认下单' : 'Confirm Order')) }}
        </view>
        <view v-if="readback" class="voice-result readback">{{ readback }}</view>
        <view v-if="message" class="voice-result">{{ message }}</view>
        <view v-if="error" class="error-box" style="margin-top: 12px;">
          {{ error }}<view class="btn" @click="submit">{{ t('common.retry') }}</view>
        </view>
      </block>
    </view>

    <view v-if="loading" class="card loading-box">{{ t('common.loading') }}</view>
    <view v-if="error && !appointments.length" class="card error-box">{{ error }}<view class="btn" @click="load">{{ t('common.reload') }}</view></view>

    <view class="card">
      <view class="row">
        <text class="title" style="margin:0">{{ t('appointment.existing') }}</text>
        <DemoName :name="users.elderName || ''" />
      </view>
      <view v-for="a in appointments" :key="a.id" class="item">
        <view class="row">
          <text>{{ mapValue('services', a.serviceType) }} · {{ a.serviceDate }} {{ a.timeSlot }}</text>
          <text class="badge">{{ mapValue('statuses', a.status) }}</text>
        </view>
        <text class="subtitle">{{ mapValue('addresses', a.address) }}</text>
        <text class="subtitle">{{ t('common.bookingCreated', { no: 'YY-' + a.id, status: mapValue('statuses', a.status) }) }}</text>
        <view class="btn secondary" @click="cancel(a.id)">{{ t('appointment.cancelBooking') }}</view>
      </view>
      <view v-if="!appointments.length && !error" class="empty-box">{{ t('appointment.empty') }}</view>
    </view>
    <MedicalNote />
  </view>
</template>

<style scoped>
.voice-result { margin-top: 12px; background: #EAF6F3; padding: 12px; border-radius: 10px; font-size: var(--fs-body); }
.readback { border-left: 5px solid var(--brand); font-weight: 700; }
.item { padding: 12px 0; border-top: 1px solid var(--border); }
.item:first-of-type { border-top: none; }
.mode-row { display: flex; gap: 8px; margin: 10px 0 14px; }
.mode-chip { padding: 8px 14px; border: 2px solid var(--border); border-radius: 999px; font-size: var(--fs-small); }
.mode-chip.active { background: var(--brand); color: #fff; border-color: var(--brand); }
.btn.disabled { opacity: .6; }
.distance-line { display: block; margin-top: 6px; color: #0F4C46; font-size: var(--fs-small); font-weight: 700; }
</style>
