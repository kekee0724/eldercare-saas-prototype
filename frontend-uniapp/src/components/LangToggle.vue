<script setup lang="ts">
import { t, toggleLocale } from '../i18n'
</script>

<template>
  <view class="lang-bar">
    <text class="lang-label">{{ t('common.demoNotice') }}</text>
    <view class="lang-btn" @click="toggleLocale">{{ t('common.langToggle') }}</view>
  </view>
</template>

<style scoped>
.lang-bar {
  display: flex; align-items: center; justify-content: space-between; gap: 10px;
  margin-bottom: 12px;
}
.lang-label { font-size: var(--fs-small); color: var(--subtext); }
.lang-btn {
  border: 2px solid var(--brand); color: var(--brand); background: var(--card);
  border-radius: 999px; padding: 6px 14px; font-size: var(--fs-small); font-weight: 700;
  white-space: nowrap;
}
</style>
