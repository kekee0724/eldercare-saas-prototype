<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { publicTenants, resolveLocation, formatDistanceKm, TenantDirectoryItem, LocationState, DEMO_LOCATION } from '../../api/session'
import { elderMode } from '../../api/elder-mode'
import { locale, setNavTitle } from '../../i18n'
import LangToggle from '../../components/LangToggle.vue'
import IdentityBar from '../../components/IdentityBar.vue'

const tenantType = ref('')
const typeName = ref('')
const items = ref<TenantDirectoryItem[]>([])
const loading = ref(true)
const error = ref('')
const loc = ref<LocationState>(DEMO_LOCATION)

async function load() {
  loading.value = true
  error.value = ''
  try {
    loc.value = await resolveLocation()
    const res = await publicTenants(tenantType.value || undefined, loc.value)
    items.value = res.items
    typeName.value = res.items[0]?.tenantTypeName || ''
  } catch (e: any) {
    error.value = locale.value === 'zh' ? '机构列表加载失败，请重试' : 'Failed to load organisations'
  } finally {
    loading.value = false
  }
}

function choose(item: TenantDirectoryItem) {
  if (item.status !== 'ACTIVE') {
    uni.showToast({ icon: 'none', title: '这个服务站暂时停止服务了，请联系社区工作人员', duration: 3500 })
    return
  }
  uni.navigateTo({ url: `/pages/tenant/phone?tenantId=${encodeURIComponent(item.tenantId)}` })
}

onShow(() => setNavTitle('nav.tenantOrg'))
onMounted(() => {
  const pages = getCurrentPages()
  const current = pages[pages.length - 1] as any
  if (current?.options?.type) tenantType.value = String(current.options.type)
  load()
})
</script>

<template>
  <view :class="['page-wrap', { 'elder-mode': elderMode.enabled }]">
    <LangToggle />
    <IdentityBar />
    <view class="hero">
      <text class="hero-title">{{ locale === 'zh' ? '选择具体机构' : 'Choose Organisation' }}</text>
      <text class="hero-sub">{{ locale === 'zh'
        ? '第 2 步 / 共 3 步：选机构 → 手机号验证码登录（演示验证码 246810）'
        : 'Step 2 of 3: Organisation → Phone code sign-in (demo code 246810)' }}</text>
    </view>

    <view class="card location-note">{{ loc.source === 'DEMO'
      ? (locale === 'zh' ? '演示位置 · 定位权限未授予，机构距离按演示坐标计算' : 'Demo location · permission denied, distances use demo coordinates')
      : (locale === 'zh' ? '设备定位已启用，机构距离按当前位置计算' : 'Device location enabled, distances use current position') }}</view>

    <view v-if="loading" class="card loading-box">{{ locale === 'zh' ? '正在加载…' : 'Loading…' }}</view>
    <view v-if="error" class="card error-box">{{ error }}<view class="btn" @click="load">{{ locale === 'zh' ? '重新加载' : 'Retry' }}</view></view>

    <view v-for="item in items" :key="item.tenantId" class="card org-card" :class="{ disabled: item.status !== 'ACTIVE' }" @click="choose(item)">
      <view class="row">
        <text class="title" style="margin:0">{{ item.displayName }}</text>
        <text class="demo-pill">{{ locale === 'zh' ? '演示' : 'Demo' }}</text>
      </view>
      <text class="subtitle">{{ locale === 'zh' ? '所属片区：' : 'Area: ' }}{{ item.communityLabel }} · {{ item.tenantTypeName }}</text>
      <text v-if="formatDistanceKm(item.distanceKm)" class="distance">{{ locale === 'zh' ? '距您' : 'Distance' }} {{ formatDistanceKm(item.distanceKm) }}</text>
      <text v-if="item.status === 'ACTIVE'" class="subtitle">{{ locale === 'zh' ? '点击选择并进入手机号登录 ›' : 'Tap to continue to phone sign-in ›' }}</text>
      <text v-else class="stopped">{{ locale === 'zh' ? '这个服务站暂时停止服务了，请联系社区工作人员' : 'This service station is temporarily unavailable' }}</text>
    </view>
    <view v-if="!loading && !error && !items.length" class="card empty-box">{{ locale === 'zh' ? '暂无可选择的机构' : 'No organisations available' }}</view>
  </view>
</template>

<style scoped>
.hero { background: linear-gradient(135deg, #1E6F67, #0F4C46); color: #fff; border-radius: 16px; padding: 20px 18px; margin-bottom: 14px; }
.hero-title { display: block; font-size: var(--fs-title); font-weight: 800; }
.hero-sub { display: block; font-size: var(--fs-small); opacity: .9; margin-top: 6px; }
.org-card { cursor: pointer; }
.org-card.disabled { opacity: .68; }
.demo-pill { display: inline-block; padding: 3px 8px; border-radius: 999px; background: var(--brand); color: #fff; font-size: 12px; font-weight: 700; }
.stopped { display: block; margin-top: 6px; color: #922B21; font-size: var(--fs-small); }
.location-note { background: #EAF6F3; color: #0F4C46; font-size: var(--fs-small); }
.distance { display: block; margin-top: 4px; color: #0F4C46; font-size: var(--fs-small); font-weight: 700; }
.title, .subtitle { display: block; }
</style>
