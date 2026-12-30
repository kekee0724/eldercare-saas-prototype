#!/bin/bash
# 在普通 macOS 终端（非沙箱化 App 的进程链）执行一次，把后端交给 launchd 托管。
# 前置条件：~/Library/LaunchAgents/com.eldercare.backend.plist 已安装（RunAtLoad + KeepAlive）。
# 切换后 deploy/supervisor.sh 会自动检测到 launchd 已接管后端并停止干预，无需手动停止。
set -euo pipefail
LABEL="com.eldercare.backend"
PLIST="$HOME/Library/LaunchAgents/${LABEL}.plist"
DOMAIN="gui/$(id -u)"

if launchctl print "${DOMAIN}/${LABEL}" >/dev/null 2>&1; then
  echo "[OK] ${LABEL} 已由 launchd 托管，无需重复 bootstrap。"
  exit 0
fi

plutil -lint "$PLIST"

# 停止当前由 supervisor 启动的后端，避免与 launchd 的 RunAtLoad 争抢 8081
OLD_PID="$(lsof -nP -iTCP:8081 -sTCP:LISTEN -t 2>/dev/null | head -1 || true)"
if [ -n "$OLD_PID" ]; then
  echo "[INFO] 停止 supervisor 启动的后端 pid=${OLD_PID}"
  kill "$OLD_PID" 2>/dev/null || true
  for _ in 1 2 3 4 5 6 7 8 9 10; do
    lsof -nP -iTCP:8081 -sTCP:LISTEN >/dev/null 2>&1 || break
    sleep 0.5
  done
fi

launchctl bootout "${DOMAIN}/${LABEL}" 2>/dev/null || true
launchctl bootstrap "$DOMAIN" "$PLIST"
launchctl enable "${DOMAIN}/${LABEL}"

for _ in 1 2 3 4 5 6 7 8 9 10 11 12; do
  if curl -fsS --max-time 2 http://127.0.0.1:8081/api/system/health >/dev/null 2>&1; then
    break
  fi
  sleep 1
done

launchctl print "${DOMAIN}/${LABEL}" | grep -E "state = |pid = |program = "
echo "[OK] ${LABEL} 已由 launchd 托管；kill 后端进程后 KeepAlive 会自动拉起。"
