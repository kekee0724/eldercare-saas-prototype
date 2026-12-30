#!/bin/bash
# 当前会话无法 bootstrap launchd 时的等效保活：每 5 秒巡检并拉起缺失/假死服务。
# 后端额外做 HTTP 健康检查；若 launchd 已接管 com.eldercare.backend，则本脚本不再干预后端。
# 用户登录/重启后，~/Library/LaunchAgents/com.eldercare.backend.plist（RunAtLoad+KeepAlive）由 launchd 托管。
set -uo pipefail
unset BASH_ENV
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

backend_healthy() {
  curl -fsS --max-time 3 http://127.0.0.1:8081/api/system/health >/dev/null 2>&1
}

launchd_owns_backend() {
  launchctl print "gui/$(id -u)/com.eldercare.backend" >/dev/null 2>&1
}

last_start_of() {
  case "$1" in
    mysql) echo "${LAST_MYSQL:-0}" ;; redis) echo "${LAST_REDIS:-0}" ;;
    backend) echo "${LAST_BACKEND:-0}" ;; erupt) echo "${LAST_ERUPT:-0}" ;;
    iot) echo "${LAST_IOT:-0}" ;; nginx) echo "${LAST_NGINX:-0}" ;;
  esac
}

remember_start() {
  local now
  now="$(date +%s)"
  case "$1" in
    mysql) LAST_MYSQL=$now ;; redis) LAST_REDIS=$now ;;
    backend) LAST_BACKEND=$now ;; erupt) LAST_ERUPT=$now ;;
    iot) LAST_IOT=$now ;; nginx) LAST_NGINX=$now ;;
  esac
}

start_one() {
  local svc="$1"
  local now
  now="$(date +%s)"
  if (( now - $(last_start_of "$svc") < 12 )); then
    return 0
  fi
  remember_start "$svc"
  "$REPO/deploy/start-service.sh" "$svc" >> "$DEMO/logs/${svc}.out.log" 2>> "$DEMO/logs/${svc}.err.log" &
  echo "[$(date +%H:%M:%S)] started $svc pid=$!" >> "$DEMO/logs/supervisor.log"
}

while true; do
  for svc in mysql redis backend erupt iot nginx; do
    if [ "$svc" = "backend" ]; then
      if launchd_owns_backend; then
        continue
      fi
      if ! backend_healthy; then
        start_one "$svc"
      fi
    elif ! is_up "$(port_of "$svc")"; then
      start_one "$svc"
    fi
  done
  sleep 5
done
