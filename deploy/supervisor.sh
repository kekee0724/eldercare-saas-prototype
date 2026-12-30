#!/bin/bash
# 当前会话无法 bootstrap launchd 时的等效保活：每 5 秒检查端口并拉起缺失服务。
# LaunchAgents plist（KeepAlive+RunAtLoad）已安装，用户登录/重启后由 launchd 接管。
set -uo pipefail
REPO="$HOME/eldercare-saas-prototype"
DEMO="$HOME/.eldercare-demo"
mkdir -p "$DEMO/logs"

port_of() {
  case "$1" in
    mysql) echo 3307 ;; redis) echo 6380 ;; backend) echo 8081 ;;
    erupt) echo 8083 ;; iot) echo 18090 ;; nginx) echo 18088 ;;
  esac
}

is_up() {
  lsof -nP -iTCP:"$1" -sTCP:LISTEN >/dev/null 2>&1
}

start_one() {
  local svc="$1"
  "$REPO/deploy/start-service.sh" "$svc" >> "$DEMO/logs/${svc}.out.log" 2>> "$DEMO/logs/${svc}.err.log" &
  echo "[$(date +%H:%M:%S)] started $svc pid=$!" >> "$DEMO/logs/supervisor.log"
}

while true; do
  for svc in mysql redis backend erupt iot nginx; do
    if ! is_up "$(port_of "$svc")"; then
      start_one "$svc"
    fi
  done
  sleep 5
done
