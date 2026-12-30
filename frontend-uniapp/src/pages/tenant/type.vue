<script setup lang="ts">
import { onMounted } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { locale, setNavTitle } from '../../i18n'
import LangToggle from '../../components/LangToggle.vue'

/** 旧「先选机构类型」入口已停用：统一重定向到手机号验证码登录第 1 步。 */
onShow(() => setNavTitle('nav.tenantPhone'))
onMounted(() => {
  uni.reLaunch({ url: '/pages/tenant/phone' })
})
</script>

<template>
  <view class="page-wrap">
    <LangToggle />
    <view class="hero">
      <text class="hero-title">{{ locale === 'zh' ? '登录顺序已统一' : 'Unified Sign-in Order' }}</text>
      <text class="hero-sub">{{ locale === 'zh'
        ? '请先输入手机号与验证码完成身份验证，再选择机构，正在跳转…'
        : 'Verify your phone number and code first, then choose an organisation. Redirecting…' }}</text>
    </view>
    <view class="btn" @click="uni.reLaunch({ url: '/pages/tenant/phone' })">
      {{ locale === 'zh' ? '前往手机号验证' : 'Go to Phone Verification' }}
    </view>
  </view>
</template>

<style scoped>
.hero { background: linear-gradient(135deg, #1E6F67, #0F4C46); color: #fff; border-radius: 16px; padding: 20px 18px; margin-bottom: 14px; }
.hero-title { display: block; font-size: var(--fs-title); font-weight: 800; }
.hero-sub { display: block; font-size: var(--fs-small); opacity: .9; margin-top: 6px; }
</style>
