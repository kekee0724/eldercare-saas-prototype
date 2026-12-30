<script setup lang="ts">
import { locale } from '../i18n'
</script>

<template>
  <text class="medical-note">{{ locale === 'zh' ? '模拟测量·演示数据·非医疗诊断' : 'Simulated measurement · Demo data · Not medical diagnosis' }}</text>
</template>

<style scoped>
.medical-note {
  display: inline-block; margin-top: 6px; padding: 4px 8px; border-radius: 8px;
  background: #FFF7E6; color: #9A5B00; font-size: 12px; line-height: 1.4;
}
</style>
