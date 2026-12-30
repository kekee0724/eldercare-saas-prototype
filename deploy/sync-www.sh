#!/bin/bash
# 同步静态产物到 Nginx 单入口根目录 ~/.eldercare-demo/www（不复制公司代码/素材）
set -euo pipefail
REPO="$HOME/eldercare-saas-prototype"
WWW="$HOME/.eldercare-demo/www"
mkdir -p "$WWW/site/shots" "$WWW/site/design" "$WWW/h5" "$WWW/robot" "$WWW/iot" "$WWW/download" "$WWW/shared"

# 覆盖式同步（不做批量删除，避免触发安全删除确认；目录结构与文件名与上游一致）
cp -R "$REPO/frontend-uniapp/dist/build/h5/." "$WWW/h5/"
cp -R "$REPO/robot-simulator/." "$WWW/robot/"
mkdir -p "$WWW/iot"
cp "$REPO/iot-simulator/panel.html" "$WWW/iot/panel.html"
cp -R "$REPO/deploy/download/." "$WWW/download/"
cp -R "$REPO/deploy/www/shared/." "$WWW/shared/"
cp -R "$REPO/deploy/www/site/." "$WWW/site/"
mkdir -p "$WWW/site/shots" "$WWW/site/design"
for ID in 01-h5-home 02-h5-appointment 03-h5-orders 06-h5-tasks 10-robot-voice 11-iot-panel 08-robot-home 12-download ai-voice-bp ai-health-summary; do
  cp "$REPO/docs/screenshots/i18n/$ID-zh.png" "$WWW/site/shots/"
  cp "$REPO/docs/screenshots/i18n/$ID-en.png" "$WWW/site/shots/"
done
cp -R "$REPO/docs/design/." "$WWW/site/design/"
cp "$REPO/docs/gemini-design-20261230.md" "$WWW/site/design/gemini-design-20261230.md"
cp "$REPO/android-robot/app/build/outputs/apk/debug/app-debug.apk" "$WWW/download/anban-2.0.1.apk"
cp "$REPO/deploy/download/anban-bp-simulator-1.0.0.apk" "$WWW/download/anban-bp-simulator-1.0.0.apk"
echo "www synced: site / h5 / robot / iot / download / shared ($(ls "$WWW/site/shots" | wc -l | tr -d ' ') bilingual shots)"
echo "anban-2.0.1.apk sha256: $(shasum -a 256 "$WWW/download/anban-2.0.1.apk" | awk '{print $1}')"
echo "anban-bp-simulator-1.0.0.apk sha256: $(shasum -a 256 "$WWW/download/anban-bp-simulator-1.0.0.apk" | awk '{print $1}')"
