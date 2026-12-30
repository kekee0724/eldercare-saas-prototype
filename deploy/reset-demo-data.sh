#!/bin/bash
# 演示数据定时重置：仅重灌 T-DEMO-001 演示租户，真实租户（is_demo=0）完全不动
set -euo pipefail
REPO="$HOME/eldercare-saas-prototype"
DEMO="$HOME/.eldercare-demo"
ENV_FILE="$DEMO/env"
[ -f "$ENV_FILE" ] && { set -a; source "$ENV_FILE"; set +a; }

MYSQL_PORT="${MYSQL_PORT:-3307}"
MYSQL_USER="${MYSQL_USER:-eldercare}"
MYSQL_PASSWORD="${MYSQL_PASSWORD:?MYSQL_PASSWORD required in ~/.eldercare-demo/env}"
MYSQL_DB="${MYSQL_DB:-eldercare}"
REDIS_PORT="${REDIS_PORT:-6380}"
MYSQL="mysql -h 127.0.0.1 -P $MYSQL_PORT -u $MYSQL_USER -p$MYSQL_PASSWORD $MYSQL_DB"

# 仅删除演示租户行，真实租户隔离校验
for TABLE in appointment care_task service_order health_record notification iot_device sys_user; do
  $MYSQL -e "DELETE FROM $TABLE WHERE tenant_id = 'T-DEMO-001';"
done
# 重灌演示 seed（去掉 USE eldercare 行）
grep -v '^USE eldercare;' "$REPO/backend/src/main/resources/db/data.sql" | $MYSQL

# 仅清理演示租户 Redis 缓存与演示租户 refresh token
REDIS="redis-cli -h 127.0.0.1 -p $REDIS_PORT"
for PATTERN in "eldercare:health:latest:*" "eldercare:appointment:lock:*" "eldercare:iot:heartbeat:*"; do
  $REDIS --scan --pattern "$PATTERN" | xargs -r $REDIS DEL >/dev/null || true
done
$REDIS --scan --pattern "eldercare:auth:refresh:*" | while read -r KEY; do
  VAL="$($REDIS GET "$KEY" || true)"
  case "$VAL" in "T-DEMO-001|"*) $REDIS DEL "$KEY" >/dev/null ;; esac
done

echo "[reset] demo tenant rows:"
for TABLE in sys_user health_record service_order appointment care_task; do
  COUNT=$($MYSQL -N -e "SELECT COUNT(*) FROM $TABLE WHERE tenant_id='T-DEMO-001';")
  echo "  $TABLE=$COUNT"
done
echo "[reset] real tenants untouched:"
$MYSQL -e "SELECT tenant_id, name, status, is_demo FROM sys_tenant WHERE is_demo = 0;"
