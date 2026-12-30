<script setup lang="ts">
import { t } from '../i18n'
import { elderMode } from '../api/elder-mode'
import type { PendingAction } from '../api/session'

const emit = defineEmits<{
  (e: 'request', action: Exclude<PendingAction, null>, labelKey: string): void
}>()

function pick(action: Exclude<PendingAction, null>, labelKey: string) {
  emit('request', action, labelKey)
}
</script>

<template>
  <view :class="{ 'elder-mode': elderMode.enabled }">
    <view class="hero browse-hero">
      <view class="brand-row">
        <image class="brand-icon" src="/static/anban-service-icon.png" mode="aspectFit" />
        <view class="brand-text">
          <text class="hero-title">{{ t('browse.heroTitle') }}</text>
          <text class="hero-sub">{{ t('browse.heroSub') }}</text>
        </view>
      </view>
      <text class="hero-demo">{{ t('browse.badge') }}</text>
      <text class="browse-eyebrow">{{ t('browse.eyebrow') }}</text>
      <text class="browse-intro">{{ t('browse.intro') }}</text>
    </view>

    <view class="card">
      <text class="title">{{ t('browse.aboutTitle') }}</text>
      <text class="subtitle">{{ t('browse.aboutSub') }}</text>
      <text class="browse-body">{{ t('browse.aboutBody') }}</text>
    </view>

    <view class="card">
      <text class="title">{{ t('browse.serviceTitle') }}</text>
      <text class="subtitle">{{ t('browse.serviceSub') }}</text>
      <text class="browse-body">{{ t('browse.service1') }}</text>
      <text class="browse-body">{{ t('browse.service2') }}</text>
      <text class="browse-body">{{ t('browse.service3') }}</text>
    </view>

    <view class="card">
      <text class="title">{{ t('browse.scienceTitle') }}</text>
      <text class="subtitle">{{ t('browse.scienceSub') }}</text>
      <text class="browse-body">{{ t('browse.science1') }}</text>
      <text class="browse-body">{{ t('browse.science2') }}</text>
      <text class="browse-note">{{ t('browse.scienceNote') }}</text>
    </view>

    <view class="card">
      <text class="title">{{ t('browse.downloadTitle') }}</text>
      <text class="subtitle">{{ t('browse.downloadSub') }}</text>
      <text class="browse-body">{{ t('browse.download1') }}</text>
      <text class="browse-body">{{ t('browse.download2') }}</text>
      <text class="browse-body">{{ t('browse.download3') }}</text>
      <text class="browse-body">{{ t('browse.download4') }}</text>
      <text class="browse-note">{{ t('browse.download5') }}</text>
    </view>

    <text class="section-title">{{ t('browse.featuresTitle') }}</text>
    <view class="grid">
      <view class="btn" @click="pick('appointment', 'browse.booking')">{{ t('browse.booking') }}</view>
      <view class="btn secondary" @click="pick('orders', 'browse.orders')">{{ t('browse.orders') }}</view>
      <view class="btn secondary" @click="pick('health', 'browse.health')">{{ t('browse.health') }}</view>
      <view class="btn secondary" @click="pick('voice', 'browse.voice')">{{ t('browse.voice') }}</view>
      <view class="btn secondary" @click="pick('tasks', 'browse.tasks')">{{ t('browse.tasks') }}</view>
      <view class="btn secondary" @click="pick('call', 'browse.call')">{{ t('browse.call') }}</view>
    </view>
    <view class="card feature-hints">
      <text class="subtitle">{{ t('browse.bookingSub') }}</text>
      <text class="subtitle">{{ t('browse.healthSub') }}</text>
      <text class="subtitle">{{ t('browse.voiceSub') }}</text>
      <text class="subtitle">{{ t('browse.tasksSub') }}</text>
      <text class="subtitle">{{ t('browse.callSub') }}</text>
    </view>

    <view class="btn" @click="pick('home', 'browse.signIn')">{{ t('browse.signIn') }}</view>
    <text class="browse-footer">{{ t('browse.footer') }}</text>
  </view>
</template>

<style scoped>
.browse-hero { padding: 22px 18px; }
.brand-row { display: flex; align-items: center; gap: 12px; }
.brand-icon { width: 52px; height: 52px; border-radius: 12px; flex-shrink: 0; }
.brand-text { display: flex; flex-direction: column; }
.hero-title { display: block; font-size: var(--fs-title); font-weight: 800; }
.hero-sub { display: block; font-size: var(--fs-small); opacity: .92; margin-top: 4px; }
.hero-demo { display: block; font-size: var(--fs-small); opacity: .78; margin-top: 10px; }
.browse-eyebrow { display: block; font-size: var(--fs-title); font-weight: 800; margin-top: 14px; }
.browse-intro { display: block; font-size: var(--fs-small); line-height: 1.6; margin-top: 6px; opacity: .95; }
.section-title { display: block; font-size: var(--fs-body); font-weight: 700; margin: 16px 0 8px; color: var(--brand); }
.browse-body { display: block; font-size: var(--fs-small); color: var(--text); line-height: 1.6; margin-top: 6px; }
.browse-note { display: block; font-size: var(--fs-small); color: var(--subtext); line-height: 1.5; margin-top: 8px; }
.feature-hints { margin-top: 12px; }
.feature-hints .subtitle { display: block; margin-top: 4px; }
.browse-footer { display: block; text-align: center; font-size: var(--fs-small); color: var(--subtext); margin: 12px 0 20px; }
</style>
