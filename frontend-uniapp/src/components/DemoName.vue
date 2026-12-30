<script setup lang="ts">
import { locale } from '../i18n'

defineProps<{ name: string }>()
</script>

<template>
  <text class="demo-name-wrap">{{ name }}<text class="demo-name-pill">{{ locale === 'zh' ? '演示' : 'Demo' }}</text></text>
</template>

<style scoped>
.demo-name-wrap { display: inline-flex; align-items: center; gap: 6px; }
.demo-name-pill {
  display: inline-block; font-size: 12px; font-weight: 700; line-height: 1.2;
  padding: 2px 7px; border-radius: 999px; background: #0F766E; color: #FFFFFF;
  vertical-align: middle;
}
</style>
