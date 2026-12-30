#!/bin/bash
# 演示数据定时重置：重灌 T-DEMO-001（榕安邻里照护站）并同步 T-DEMO-002（松和长者颐养中心）演示姓名，
# 真实租户（is_demo=0）完全不动；P0 更名后姓名旁「演示」标记由前端渲染，不写入 name 字段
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
for TABLE in appointment care_task service_order health_record notification iot_device family_call_record family_contact sys_user; do
  $MYSQL -e "DELETE FROM $TABLE WHERE tenant_id = 'T-DEMO-001';"
done
# 重灌演示 seed（去掉 USE eldercare 行）：已包含榕安邻里照护站的新姓名与新地址
grep -v '^USE eldercare;' "$REPO/backend/src/main/resources/db/data.sql" | $MYSQL
# 幂等同步第二演示租户姓名（与 SaasSchemaMigration 保持一致），旧名清零
$MYSQL -e "
UPDATE sys_user SET name='顾秋兰' WHERE tenant_id='T-DEMO-002' AND id=101;
UPDATE sys_user SET name='顾明轩' WHERE tenant_id='T-DEMO-002' AND id=102;
UPDATE sys_user SET name='林晓燕' WHERE tenant_id='T-DEMO-002' AND id=103;
UPDATE sys_user SET name='许玉琴' WHERE tenant_id='T-DEMO-002' AND id=104;
UPDATE sys_user SET name='许建平' WHERE tenant_id='T-DEMO-002' AND id=105;
"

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
