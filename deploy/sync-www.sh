#!/bin/bash
# 同步静态产物到 Nginx 单入口根目录 ~/.eldercare-demo/www（不复制公司代码/素材）
set -euo pipefail
REPO="$HOME/eldercare-saas-prototype"
WWW="$HOME/.eldercare-demo/www"
mkdir -p "$WWW/h5" "$WWW/robot" "$WWW/iot" "$WWW/download" "$WWW/shared"

rm -rf "$WWW/h5" "$WWW/robot" "$WWW/iot" "$WWW/download" "$WWW/shared"
cp -R "$REPO/frontend-uniapp/dist/build/h5" "$WWW/h5"
cp -R "$REPO/robot-simulator" "$WWW/robot"
mkdir -p "$WWW/iot"
cp "$REPO/iot-simulator/panel.html" "$WWW/iot/panel.html"
cp -R "$REPO/deploy/download/." "$WWW/download/"
cp -R "$REPO/deploy/www/shared/." "$WWW/shared/"
cp "$REPO/android-robot/app/build/outputs/apk/debug/app-debug.apk" "$WWW/download/eldercare-robot-1.0.0.apk"
echo "www synced: h5 / robot / iot / download / shared"
