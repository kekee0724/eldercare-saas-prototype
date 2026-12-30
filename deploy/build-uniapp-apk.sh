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

# 同步 H5 产物到内置 assets：过期 hash 文件移入临时备份目录（不删除），保证包内无旧版文案
python3 - "$UNI/dist/build/h5" "$ASSETS" <<'PY'
import os, shutil, sys, tempfile
src, dst = sys.argv[1], sys.argv[2]
os.makedirs(dst, exist_ok=True)
def files(root):
    out = set()
    for base, _, names in os.walk(root):
        for n in names:
            out.add(os.path.relpath(os.path.join(base, n), root))
    return out
stale = files(dst) - files(src)
if stale:
    backup = os.path.join(tempfile.gettempdir(), 'eldercare-stale-assets-' + str(os.getpid()))
    for rel in sorted(stale):
        s, d = os.path.join(dst, rel), os.path.join(backup, rel)
        os.makedirs(os.path.dirname(d), exist_ok=True)
        os.replace(s, d)
    print('过期 hash 文件已移至临时备份:', backup, len(stale), '个')
for rel in sorted(files(src)):
    s, d = os.path.join(src, rel), os.path.join(dst, rel)
    os.makedirs(os.path.dirname(d), exist_ok=True)
    shutil.copy2(s, d)
PY

cd "$SHELL"
./gradlew :app:assembleDebug

APK="$SHELL/app/build/outputs/apk/debug/app-debug.apk"
mkdir -p "$REPO/.runtime/apks"
cp "$APK" "$REPO/.runtime/apks/eldercare-uniapp-1.0.1.apk"
echo "uni-app APK: $APK"
shasum -a 256 "$APK"
