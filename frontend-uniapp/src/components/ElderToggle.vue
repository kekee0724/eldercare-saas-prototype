<script setup lang="ts">
import { elderMode, toggleElderMode } from '../api/elder-mode'
import { t } from '../i18n'
</script>

<template>
  <view class="toggle-row" @click="toggleElderMode">
    <view>
      <text class="toggle-title">{{ t('common.elderTitle') }}</text>
      <text class="toggle-sub">{{ elderMode.enabled ? t('common.elderOn') : t('common.elderOff') }}</text>
    </view>
    <view :class="['switch-box', elderMode.enabled ? 'on' : '']">
      <view class="switch-dot" />
    </view>
  </view>
</template>

<style scoped>
.toggle-row {
  display: flex; align-items: center; justify-content: space-between;
  background: var(--card); border: 2px solid var(--brand); border-radius: 14px;
  padding: 12px 16px; margin-bottom: 16px;
}
.toggle-title { display: block; font-size: var(--fs-body); font-weight: 700; color: var(--text); }
.toggle-sub { display: block; font-size: var(--fs-small); color: var(--subtext); margin-top: 2px; }
.switch-box {
  width: 56px; height: 32px; border-radius: 999px; background: #CBD5D1;
  padding: 3px; box-sizing: border-box; transition: background .2s;
}
.switch-box.on { background: var(--brand); }
.switch-dot { width: 26px; height: 26px; border-radius: 50%; background: #fff; transition: transform .2s; }
.switch-box.on .switch-dot { transform: translateX(24px); }
</style>
