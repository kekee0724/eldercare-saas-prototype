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
for ID in 00-site-home 01-h5-home 02-h5-appointment 03-h5-orders 04-h5-order-detail 05-h5-health 06-h5-tasks 07-h5-task-record 08-robot-home 09-robot-health 10-robot-voice 11-iot-panel 12-download 13-download-debug 13-admin-login 14-h5-browse-home 15-h5-phone-verify 16-h5-org-choice ai-voice-bp ai-health-summary family-call-list family-call-confirm; do
  cp "$REPO/docs/screenshots/i18n/$ID-zh.png" "$WWW/site/shots/"
  cp "$REPO/docs/screenshots/i18n/$ID-en.png" "$WWW/site/shots/"
done
cp -R "$REPO/docs/design/." "$WWW/site/design/"
cp "$REPO/docs/gemini-design-20261230.md" "$WWW/site/design/gemini-design-20261230.md"
# 定向同步发布 APK：不以构建目录 app-debug.apk 覆盖下载目录，防止版本/字节漂移
APKS="$REPO/.runtime/apks"
for F in anban-2.0.14.apk anban-2.0.13.apk anban-2.0.12.apk anban-2.0.11.apk anban-2.0.10.apk anban-2.0.9.apk anban-2.0.8.apk anban-2.0.7.apk anban-2.0.6.apk anban-2.0.5.apk anban-2.0.4.apk anban-2.0.3.apk anban-2.0.2.apk anban-2.0.1.apk \
         anban-health-1.1.6.apk anban-health-1.1.5.apk anban-health-1.1.4.apk anban-health-1.1.3.apk anban-health-1.1.2.apk anban-health-1.1.1.apk anban-health-1.1.0.apk \
         anban-service-1.0.8.apk anban-service-1.0.7.apk anban-service-1.0.6.apk anban-service-1.0.5.apk anban-service-1.0.3.apk \
         anban-guanjia-1.0.7.apk anban-guanjia-1.0.6.apk anban-guanjia-1.0.5.apk anban-guanjia-1.0.4.apk anban-guanjia-1.0.3.apk anban-guanjia-1.0.2.apk anban-guanjia-1.0.1.apk anban-guanjia-1.0.0.apk \
         eldercare-uniapp-1.0.1.apk eldercare-uniapp-1.0.0.apk; do
  test -f "$APKS/$F" || { echo "missing $APKS/$F" >&2; exit 1; }
  cp "$APKS/$F" "$WWW/download/$F"
done
cp "$REPO/deploy/download/anban-bp-simulator-1.0.0.apk" "$WWW/download/anban-bp-simulator-1.0.0.apk"
# 红线：历史 2.0.1 包字节保持与上一轮现网一致
HIST_SHA=$(shasum -a 256 "$WWW/download/anban-2.0.1.apk" | awk '{print $1}')
test "$HIST_SHA" = "cc89c21cafbd1065c48e786ef37986b10068a04e02beb6c8eaadb8a4d8c7c923" || {
  echo "anban-2.0.1.apk bytes changed unexpectedly: $HIST_SHA" >&2; exit 1;
}
echo "www synced: site / h5 / robot / iot / download / shared ($(ls "$WWW/site/shots" | wc -l | tr -d ' ') bilingual shots)"
for F in anban-2.0.14.apk anban-2.0.13.apk anban-2.0.12.apk anban-2.0.11.apk anban-2.0.10.apk anban-2.0.9.apk anban-2.0.8.apk anban-2.0.7.apk anban-2.0.6.apk anban-2.0.5.apk anban-2.0.4.apk anban-2.0.3.apk anban-2.0.2.apk anban-2.0.1.apk \
         anban-health-1.1.6.apk anban-health-1.1.5.apk anban-health-1.1.4.apk anban-health-1.1.3.apk anban-health-1.1.2.apk anban-health-1.1.1.apk anban-health-1.1.0.apk \
         anban-service-1.0.8.apk anban-service-1.0.7.apk anban-service-1.0.6.apk anban-service-1.0.5.apk anban-service-1.0.3.apk \
         anban-guanjia-1.0.7.apk anban-guanjia-1.0.6.apk anban-guanjia-1.0.5.apk anban-guanjia-1.0.4.apk anban-guanjia-1.0.3.apk anban-guanjia-1.0.2.apk anban-guanjia-1.0.1.apk anban-guanjia-1.0.0.apk \
         eldercare-uniapp-1.0.1.apk eldercare-uniapp-1.0.0.apk anban-bp-simulator-1.0.0.apk; do
  echo "$F sha256: $(shasum -a 256 "$WWW/download/$F" | awk '{print $1}')"
done
