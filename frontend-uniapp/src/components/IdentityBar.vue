<script setup lang="ts">
import { ref } from 'vue'
import { getSession, clearSession, getTenantUsers } from '../api/session'
import { locale, mapValue } from '../i18n'

const session = ref(getSession())
const users = ref(getTenantUsers())

function switchTenant() {
  uni.showModal({
    title: locale.value === 'zh' ? '切换机构' : 'Switch Organisation',
    content: locale.value === 'zh'
      ? '切换后将清除当前登录与页面缓存，需要重新选择机构并登录，确定继续吗？'
      : 'Switching clears your current sign-in and cached page data. Continue?',
    confirmText: locale.value === 'zh' ? '确认切换' : 'Switch',
    cancelText: locale.value === 'zh' ? '先不切换' : 'Stay',
    success: (res) => {
      if (res.confirm) {
        clearSession()
        uni.reLaunch({ url: '/pages/tenant/type' })
      }
    }
  })
}
</script>

<template>
  <view v-if="session" class="identity-bar">
    <view class="identity-row">
      <text class="identity-org">{{ mapValue('names', users.elderName) || session.displayName }}</text>
      <text class="demo-pill">{{ locale === 'zh' ? '演示' : 'Demo' }}</text>
    </view>
    <view class="identity-row sub">
      <text class="identity-meta">{{ locale === 'zh' ? '所属机构：' : 'Organisation: ' }}{{ mapValue('addresses', session.displayName) }}</text>
      <text class="identity-meta">{{ locale === 'zh' ? '老人本人数据' : 'Senior-owned data' }}</text>
      <text class="identity-switch" @click="switchTenant">{{ locale === 'zh' ? '切换机构 ›' : 'Switch ›' }}</text>
    </view>
  </view>
</template>

<style scoped>
.identity-bar {
  background: #EAF6F3;
  border: 1px solid #B6DDD6;
  border-radius: 12px;
  padding: 10px 12px;
  margin-bottom: 12px;
}
.identity-row { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.identity-row.sub { margin-top: 4px; }
.identity-org { font-size: var(--fs-body); font-weight: 700; color: #0F4C46; }
.identity-meta { font-size: var(--fs-small); color: #3C6A64; }
.identity-switch { margin-left: auto; font-size: var(--fs-small); font-weight: 700; color: var(--brand); padding: 4px 8px; }
.demo-pill {
  display: inline-block; font-size: 12px; font-weight: 700; line-height: 1.2;
  padding: 3px 8px; border-radius: 999px; background: var(--brand); color: #fff;
}
</style>
