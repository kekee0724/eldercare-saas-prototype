#!/bin/bash
# 「安伴」改名与图标预览阶段：仅同步官网 / H5 / 共享资源 / 设计源文件。
# 红线：下载页目录与 APK 保持现状完全不动，待小乐确认图标预览后再由 sync-www.sh 发布。
set -euo pipefail
REPO="$HOME/eldercare-saas-prototype"
WWW="$HOME/.eldercare-demo/www"
mkdir -p "$WWW/site/shots" "$WWW/site/design" "$WWW/h5" "$WWW/shared"
cp -R "$REPO/frontend-uniapp/dist/build/h5/." "$WWW/h5/"
cp -R "$REPO/deploy/www/shared/." "$WWW/shared/"
cp -R "$REPO/deploy/www/site/." "$WWW/site/"
mkdir -p "$WWW/site/shots" "$WWW/site/design"
for ID in 01-h5-home 02-h5-appointment 03-h5-orders 06-h5-tasks 10-robot-voice 11-iot-panel 08-robot-home 12-download ai-voice-bp ai-health-summary; do
  cp "$REPO/docs/screenshots/i18n/$ID-zh.png" "$WWW/site/shots/"
  cp "$REPO/docs/screenshots/i18n/$ID-en.png" "$WWW/site/shots/"
done
cp -R "$REPO/docs/design/." "$WWW/site/design/"
cp "$REPO/docs/gemini-design-20261230.md" "$WWW/site/design/gemini-design-20261230.md"
echo "synced: site / h5 / shared / design (download untouched)"
echo "download apk sha256: $(shasum -a 256 "$WWW/download/eldercare-robot-2.0.0.apk" | awk '{print $1}')"
