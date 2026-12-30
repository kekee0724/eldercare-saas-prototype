#!/bin/bash
# 一键构建「安伴家属 / Anban Family」uni-app 跨端版 Android APK：
# 1) uni-app H5 真构建（接口基址指向公网 https://eldercare.0520888.xyz/api）
# 2) 产物内置到 Android WebView 壳工程 assets/app/
# 3) assembleDebug 输出 APK 到 .runtime/apks/（构建产物不进仓）
set -euo pipefail
REPO="$HOME/eldercare-saas-prototype"
UNI="$REPO/frontend-uniapp"
SHELL="$UNI/android-shell"
ASSETS="$SHELL/app/src/main/assets/app"
export ANDROID_HOME="$REPO/.runtime/android-sdk"
export ANDROID_SDK_ROOT="$ANDROID_HOME"

cd "$UNI"
VITE_API_BASE_URL="https://eldercare.0520888.xyz/api" npm run build:h5

rm -rf "$ASSETS"
mkdir -p "$ASSETS"
cp -R "$UNI/dist/build/h5/." "$ASSETS/"

cd "$SHELL"
./gradlew :app:assembleDebug

APK="$SHELL/app/build/outputs/apk/debug/app-debug.apk"
mkdir -p "$REPO/.runtime/apks"
cp "$APK" "$REPO/.runtime/apks/eldercare-uniapp-1.0.0.apk"
echo "uni-app APK: $APK"
shasum -a 256 "$APK"
