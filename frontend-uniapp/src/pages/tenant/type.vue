<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { publicTenantTypes, demoQuickLogin, getSession } from '../../api/session'
import { elderMode } from '../../api/elder-mode'
import { locale, setNavTitle } from '../../i18n'
import LangToggle from '../../components/LangToggle.vue'

const types = ref<Array<{ tenantType: string; name: string }>>([])
const loading = ref(true)
const error = ref('')
const submitting = ref(false)
const hasSession = ref(!!getSession())

async function load() {
  loading.value = true
  error.value = ''
  try {
    const res = await publicTenantTypes()
    types.value = res.items
  } catch (e: any) {
    error.value = locale.value === 'zh' ? '机构类型加载失败，请重试' : 'Failed to load organisation types'
  } finally {
    loading.value = false
  }
}

function choose(t: string) {
  uni.navigateTo({ url: `/pages/tenant/org?type=${encodeURIComponent(t)}` })
}

async function quickLogin() {
  if (submitting.value) return
  submitting.value = true
  try {
    await demoQuickLogin()
    uni.reLaunch({ url: '/pages/index/index' })
  } catch (e: any) {
    error.value = locale.value === 'zh' ? '演示快捷登录失败，请重试' : 'Demo sign-in failed'
  } finally {
    submitting.value = false
  }
}

function continueSession() {
  uni.reLaunch({ url: '/pages/index/index' })
}

onShow(() => setNavTitle('nav.tenantType'))
onMounted(load)
</script>

<template>
  <view :class="['page-wrap', { 'elder-mode': elderMode.enabled }]">
    <LangToggle />
    <view class="hero">
      <text class="hero-title">{{ locale === 'zh' ? '选择机构类型' : 'Choose Organisation Type' }}</text>
      <text class="hero-sub">{{ locale === 'zh'
        ? '第 1 步 / 共 3 步：选机构类型 → 选机构 → 手机号验证码登录'
        : 'Step 1 of 3: Type → Organisation → Phone code sign-in' }}</text>
    </view>

    <view v-if="hasSession" class="card">
      <text class="title">{{ locale === 'zh' ? '继续使用当前机构' : 'Continue Current Organisation' }}</text>
      <view class="btn secondary" @click="continueSession">{{ locale === 'zh' ? '进入已登录的业务页' : 'Open Signed-in App' }}</view>
    </view>

    <view v-if="loading" class="card loading-box">{{ locale === 'zh' ? '正在加载…' : 'Loading…' }}</view>
    <view v-if="error" class="card error-box">{{ error }}<view class="btn" @click="load">{{ locale === 'zh' ? '重新加载' : 'Retry' }}</view></view>

    <view v-for="item in types" :key="item.tenantType" class="card type-card" @click="choose(item.tenantType)">
      <view class="row">
        <text class="title" style="margin:0">{{ item.name }}</text>
        <text class="arrow">›</text>
      </view>
      <text class="subtitle">{{ locale === 'zh' ? '点击查看该类型下的演示机构' : 'View demo organisations in this category' }}</text>
    </view>

    <view class="card">
      <text class="title">{{ locale === 'zh' ? '演示快捷登录' : 'Demo Quick Sign-in' }}</text>
      <text class="subtitle">{{ locale === 'zh'
        ? '这是演示快捷入口，跳过选机构与验证码步骤，直接进入「榕安邻里照护站」；数据均为演示数据，不含真实个人信息。'
        : 'Demo shortcut that skips organisation and code steps and enters Rong’an Neighbourhood Care Station directly. All data is demo data, with no real personal information.' }}</text>
      <view class="btn secondary" :class="{ disabled: submitting }" @click="quickLogin">
        {{ submitting ? (locale === 'zh' ? '登录中…' : 'Signing in…') : (locale === 'zh' ? '演示快捷登录（进入榕安邻里照护站）' : 'Demo Quick Sign-in') }}
      </view>
    </view>
  </view>
</template>

<style scoped>
.hero { background: linear-gradient(135deg, #1E6F67, #0F4C46); color: #fff; border-radius: 16px; padding: 20px 18px; margin-bottom: 14px; }
.hero-title { display: block; font-size: var(--fs-title); font-weight: 800; }
.hero-sub { display: block; font-size: var(--fs-small); opacity: .9; margin-top: 6px; }
.type-card { cursor: pointer; }
.arrow { font-size: 26px; color: var(--brand); font-weight: 700; }
.title, .subtitle { display: block; }
.btn.disabled { opacity: .6; }
</style>
