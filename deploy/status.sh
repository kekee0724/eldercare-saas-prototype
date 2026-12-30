#!/bin/bash
# 保活与回环绑定检查
set -euo pipefail
DEMO="$HOME/.eldercare-demo"
echo "=== launchd agents ==="
for SVC in mysql redis backend erupt iot nginx; do
  LABEL="com.eldercare.${SVC}"
  STATE=$(launchctl print "gui/$(id -u)/${LABEL}" 2>/dev/null | grep -m1 "state = " || echo "not loaded")
  echo "  $LABEL: $STATE"
done
echo "=== loopback listeners ==="
lsof -nP -iTCP -sTCP:LISTEN | grep -E ':(3307|6380|8081|8083|18090|18088|1883)\b' || true
echo "=== nginx config test ==="
/opt/homebrew/bin/nginx -p "$DEMO" -c "$DEMO/nginx.conf" -t 2>&1 | tail -3
