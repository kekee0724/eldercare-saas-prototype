<script setup lang="ts">
import { onLaunch } from '@dcloudio/uni-app'
import { initElderMode } from './api/elder-mode'
import { initI18n, locale, t } from './i18n'
import { detectAppRuntime, fetchLatestVersion, rememberUpdateLater, shouldPromptUpdate } from './api/app-version'
import { initTheme } from './api/theme'

onLaunch(() => {
  initElderMode()
  initI18n()
  initTheme()
  // 网页环境（官网/H5/管理后台/IoT 面板）一律不检查 App 更新、不弹下载提示
  if (!detectAppRuntime()) return
  // 仅原生 App 读取版本公告再决定是否提示：强制更新（低于最低支持版）不受 24h「稍后再说」抑制
  fetchLatestVersion().then((info) => {
    if (!info || !info.hasUpdate) return
    if (!info.forceUpdate && !shouldPromptUpdate()) return
    const detail = locale.value === 'zh' ? `${info.changelog}\n\n` : ''
    uni.showModal({
      title: t('common.updateTitle'),
      content: `${t('common.currentVersion')} → ${info.latestVersion}\n\n${detail}${info.forceUpdate ? t('common.updateRequired') : t('common.updateLaterHint')}`,
      showCancel: !info.forceUpdate,
      cancelText: t('common.updateLater'),
      confirmText: t('common.goDownload'),
      success: (res) => {
        if (res.confirm) {
          const url = info.downloadUrl.startsWith('http')
            ? info.downloadUrl
            : `https://eldercare.0520888.xyz${info.downloadUrl}`
          // #ifdef H5
          window.open(url, '_blank')
          // #endif
          // #ifdef APP-PLUS
          plus.runtime.openURL(url)
          // #endif
        } else if (!info.forceUpdate) {
          rememberUpdateLater()
        }
      },
    })
  })
})
</script>

<style>
:root {
  --brand: #1E6F67;
  --brand-dark: #14524B;
  --accent: #E07A3F;
  --bg: #F4F7F6;
  --card: #FFFFFF;
  --text: #1B2B2A;
  --subtext: #5A706E;
  --border: #DCE7E5;
  --fs-body: 16px;
  --fs-title: 22px;
  --fs-big: 32px;
  --fs-small: 14px;
  --btn-pad: 12px 18px;
  --card-pad: 18px;
  --input-bg: #FFFFFF;
  --input-text: #1B2B2A;
  --danger: #B91C1C;
  --on-brand: #FFFFFF;
}

/* 夜间模式：深青灰底 + 浅青白文字，大字高对比不刺眼，卡片/弹窗/输入框可读 */
:root[data-ec-theme="dark"] {
  --brand: #2DD4BF;
  --brand-dark: #0B2E2C;
  --accent: #FBBF24;
  --bg: #0E1A19;
  --card: #172A28;
  --text: #E6F4F1;
  --subtext: #A9C6C1;
  --border: #2F4B47;
  --input-bg: #1C3532;
  --input-text: #E6F4F1;
  --danger: #FCA5A5;
  --on-brand: #0B2E2C;
}

@media (prefers-color-scheme: dark) {
  :root:not([data-ec-theme="light"]) {
    --brand: #2DD4BF;
    --brand-dark: #0B2E2C;
    --accent: #FBBF24;
    --bg: #0E1A19;
    --card: #172A28;
    --text: #E6F4F1;
    --subtext: #A9C6C1;
    --border: #2F4B47;
    --input-bg: #1C3532;
    --input-text: #E6F4F1;
    --danger: #FCA5A5;
  }
}

/* 大字适老模式：字号放大、对比度增强、按钮加大（夜间同样保持字号） */
.elder-mode {
  --brand: #0B4F47;
  --brand-dark: #073A34;
  --accent: #C2571B;
  --bg: #FFFFFF;
  --card: #FFFDF5;
  --text: #000000;
  --subtext: #1A2B29;
  --border: #7A8F8C;
  --fs-body: 22px;
  --fs-title: 28px;
  --fs-big: 44px;
  --fs-small: 18px;
  --btn-pad: 20px 26px;
  --card-pad: 24px;
}

/* 大字 + 夜间：字号保持适老放大，配色切为高对比深色 */
:root.elder-mode[data-ec-theme="dark"] {
  --brand: #2DD4BF;
  --brand-dark: #0B2E2C;
  --accent: #FBBF24;
  --bg: #0E1A19;
  --card: #172A28;
  --text: #E6F4F1;
  --subtext: #A9C6C1;
  --border: #2F4B47;
  --input-bg: #1C3532;
  --input-text: #E6F4F1;
  --danger: #FCA5A5;
  --on-brand: #0B2E2C;
}

@media (prefers-color-scheme: dark) {
  :root.elder-mode:not([data-ec-theme="light"]) {
    --brand: #2DD4BF;
    --brand-dark: #0B2E2C;
    --accent: #FBBF24;
    --bg: #0E1A19;
    --card: #172A28;
    --text: #E6F4F1;
    --subtext: #A9C6C1;
    --border: #2F4B47;
    --input-bg: #1C3532;
    --input-text: #E6F4F1;
    --danger: #FCA5A5;
  }
}

body, page {
  background: var(--bg);
  color: var(--text);
  font-size: var(--fs-body);
  font-family: -apple-system, BlinkMacSystemFont, "PingFang SC", "Microsoft YaHei", sans-serif;
}

.page-wrap {
  min-height: 100vh;
  padding: 20px 16px 40px;
  max-width: 560px;
  margin: 0 auto;
  box-sizing: border-box;
}

.card {
  background: var(--card);
  border: 1px solid var(--border);
  border-radius: 16px;
  padding: var(--card-pad);
  margin-bottom: 16px;
  box-shadow: 0 2px 10px rgba(30, 111, 103, 0.06);
}

.title {
  font-size: var(--fs-title);
  font-weight: 700;
  color: var(--text);
  margin-bottom: 8px;
}

.subtitle {
  font-size: var(--fs-small);
  color: var(--subtext);
  line-height: 1.5;
}

.big-value {
  font-size: var(--fs-big);
  font-weight: 800;
  color: var(--brand);
  line-height: 1.2;
}

.btn {
  background: var(--brand);
  color: var(--on-brand);
  border-radius: 12px;
  padding: var(--btn-pad);
  font-size: var(--fs-body);
  font-weight: 700;
  text-align: center;
  margin-top: 12px;
  border: none;
  line-height: 1.4;
}

.btn.secondary {
  background: var(--card);
  color: var(--brand);
  border: 2px solid var(--brand);
}

.btn.accent {
  background: var(--accent);
}

.btn.danger {
  background: var(--danger);
}

.row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}

.field {
  margin-bottom: 14px;
}

.field-label {
  display: block;
  font-size: var(--fs-body);
  font-weight: 600;
  margin-bottom: 6px;
}

.input, .picker-box, .textarea {
  width: 100%;
  box-sizing: border-box;
  background: #FFFFFF;
  border: 2px solid var(--border);
  border-radius: 10px;
  padding: 10px 12px;
  font-size: var(--fs-body);
  color: var(--text);
  min-height: 46px;
}

.elder-mode .input, .elder-mode .picker-box, .elder-mode .textarea {
  min-height: 62px;
  border-color: #4A6461;
}

.badge {
  display: inline-block;
  padding: 4px 10px;
  border-radius: 999px;
  font-size: var(--fs-small);
  font-weight: 700;
  color: var(--on-brand);
  background: var(--brand);
}
.badge.PENDING, .badge.ASSIGNED { background: #D97706; }
.badge.ACCEPTED { background: #2563EB; }
.badge.IN_SERVICE { background: #7C3AED; }
.badge.COMPLETED { background: #15803D; }

.error-box {
  background: var(--card);
  border: 2px solid var(--danger);
  color: var(--danger);
  border-radius: 12px;
  padding: 14px;
  font-size: var(--fs-body);
}

.empty-box {
  text-align: center;
  color: var(--subtext);
  padding: 24px 10px;
  font-size: var(--fs-body);
}

.loading-box {
  text-align: center;
  color: var(--subtext);
  padding: 20px;
}
</style>

/* 夜间模式：图表/卡片/AI 回答/输入框/弹窗可读，图标与文字高对比 */
:root[data-ec-theme="dark"] .voice-result,
:root[data-ec-theme="dark"] .ai-note,
:root[data-ec-theme="dark"] .family-call-note {
  background: #1C3532;
  color: #E6F4F1;
  border-color: #2F4B47;
}
:root[data-ec-theme="dark"] .ai-answer,
:root[data-ec-theme="dark"] .ai-card-title {
  color: #E6F4F1;
}
:root[data-ec-theme="dark"] input,
:root[data-ec-theme="dark"] textarea,
:root[data-ec-theme="dark"] .input {
  background: var(--input-bg);
  color: var(--input-text);
  border-color: var(--border);
}
:root[data-ec-theme="dark"] .theme-grid .btn.active {
  background: #2DD4BF;
  color: #0B2E2C;
  border-color: #2DD4BF;
}
