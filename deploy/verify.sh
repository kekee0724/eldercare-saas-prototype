#!/bin/bash
# 本地全链路验收脚本：所有输出脱敏（不打印 JWT / 管理令牌 / 运行时密码）
set -uo pipefail
REPO="$HOME/eldercare-saas-prototype"
DEMO="$HOME/.eldercare-demo"
[ -f "$DEMO/env" ] && { set -a; source "$DEMO/env"; set +a; }
BASE="${BASE:-http://127.0.0.1:18088}"
ADMIN_TOKEN="${DEMO_ADMIN_TOKEN:-}"

# 验收脚本使用按分钟轮换的独立测试源 IP，避免与前次验收的限流计数叠加
TEST_IP="198.51.100.$(( ($(date +%s) / 60) % 200 + 10 ))"
section() { echo; echo "=== $1 ==="; }
status() { curl -sS -H "X-Forwarded-For: $TEST_IP" -o /dev/null -w '%{http_code}' "$@"; }
body() { curl -sS -H "X-Forwarded-For: $TEST_IP" "$@"; }
echo "verify source IP (synthetic): $TEST_IP"

section "1. 单入口静态与共享健康"
echo "GET / -> $(status "$BASE/")"
echo "GET /api/system/ping -> $(body "$BASE/api/system/ping" | head -c 220)"
echo
echo "GET /api/system/health -> $(body "$BASE/api/system/health" | head -c 220)"
echo
echo "GET /robot/ -> $(status "$BASE/robot/")"
echo "GET /iot/ -> $(status "$BASE/iot/")"

section "2. JWT 强鉴权与业务演示链路"
LOGIN=$(body -X POST "$BASE/api/auth/demo-login")
ACCESS=$(python3 -c 'import sys,json;d=json.load(sys.stdin);print(d["data"]["accessToken"])' <<<"$LOGIN")
echo "POST /api/auth/demo-login -> pass=$(python3 -c 'import sys,json;print(json.load(sys.stdin)["code"]==0)' <<<"$LOGIN") (token masked)"
echo "GET /api/auth/me -> $(body -H "Authorization: Bearer $ACCESS" "$BASE/api/auth/me" | head -c 220)"
echo
echo "GET /api/users -> count=$(python3 -c 'import sys,json;print(len(json.load(sys.stdin)["data"]))' <<<"$(body -H "Authorization: Bearer $ACCESS" "$BASE/api/users")")"
echo "POST /api/orders -> $(body -X POST -H "Authorization: Bearer $ACCESS" -H 'Content-Type: application/json' \
  -d '{"familyUserId":2,"elderUserId":1,"serviceType":"验证助浴","timeSlot":"2026-12-31 09:00-10:00","address":"演示地址"}' \
  "$BASE/api/orders" | head -c 180)"
echo
echo "POST /api/voice/query -> $(body -X POST -H "Authorization: Bearer $ACCESS" -H 'Content-Type: application/json' \
  -d '{"text":"帮我查一下上次量的血压","elderUserId":1,"mode":"rule"}' "$BASE/api/voice/query" | head -c 240)"
echo
echo "POST /api/iot/readings -> $(body -X POST -H "Authorization: Bearer $ACCESS" -H 'Content-Type: application/json' \
  -d '{"deviceId":"BP-DEMO-001","elderUserId":1,"systolic":136,"diastolic":86,"heartRate":76,"protocol":"HTTP"}' \
  "$BASE/api/iot/readings" | head -c 200)"
echo

section "3. IoT 面板专用前缀 /iot-api/"
echo "GET /iot-api/device/status -> $(body "$BASE/iot-api/device/status" | head -c 180)"
echo
echo "POST /iot-api/demo/one-click -> $(body -X POST -H 'Content-Type: application/json' -d '{}' "$BASE/iot-api/demo/one-click" | head -c 180)"
echo

section "4. APK 下载页与 SHA256 校验"
echo "GET /download/ -> $(status "$BASE/download/")"
curl -sS "$BASE/download/eldercare-robot-1.0.0.apk" -o "$DEMO/downloaded.apk"
echo "GET /download/eldercare-robot-1.0.0.apk -> $(shasum -a 256 "$DEMO/downloaded.apk" | awk '{print $1}')"
echo "source APK SHA256            -> $(shasum -a 256 "$REPO/android-robot/app/build/outputs/apk/debug/app-debug.apk" | awk '{print $1}')"
echo "GET /download/qr.svg -> $(status "$BASE/download/qr.svg")"

section "5. erupt 后台鉴权与只读越权"
echo "GET /admin/ (未登录) -> $(status "$BASE/admin/") (登录页，不含业务数据)"
echo "GET /admin/erupt-api/menu (未登录) -> $(status "$BASE/admin/erupt-api/menu")"
ERUPT_LOGIN=$(body -X POST "$BASE/admin/erupt-api/login" -H 'Content-Type: application/json' \
  -d '{"account":"demo","pwd":"ElderDemo@2026"}')
echo "POST /admin/erupt-api/login demo -> $(python3 -c 'import sys,json;d=json.load(sys.stdin);print("pass="+str(d.get("pass")))' <<<"$ERUPT_LOGIN")"
ETOKEN=$(python3 -c 'import sys,json;d=json.load(sys.stdin);print(d.get("token") or "")' <<<"$ERUPT_LOGIN")
echo "GET /admin/erupt-api/menu (demo) -> $(body -H "token: $ETOKEN" "$BASE/admin/erupt-api/menu" | python3 -c 'import sys,json;d=json.load(sys.stdin);print("codes="+",".join([x.get("code","") for x in d][:10]))' 2>/dev/null || echo 'see raw')"
echo "POST /admin/erupt-api/data/table/EruptUser (demo 越权访问系统用户管理) -> $(status -X POST -H "token: $ETOKEN" -H "erupt: EruptUser" -H 'Content-Type: application/json' -d '{"pageIndex":1,"pageSize":10}' "$BASE/admin/erupt-api/data/table/EruptUser")"
echo "POST /admin/erupt-api/data/table/ElderCareProfileErupt (demo 只读查看业务档案) -> $(status -X POST -H "token: $ETOKEN" -H "erupt: ElderCareProfileErupt" -H 'Content-Type: application/json' -d '{"pageIndex":1,"pageSize":10}' "$BASE/admin/erupt-api/data/table/ElderCareProfileErupt")"

section "6. 敏感/破坏性接口鉴权"
echo "DELETE /api/users/1 (无凭证) -> $(status -X DELETE "$BASE/api/users/1")"
echo "PUT /api/users/1 (无凭证) -> $(status -X PUT -H 'Content-Type: application/json' -d '{"name":"x","role":"ELDER"}' "$BASE/api/users/1")"
echo "DELETE /api/users/1 (仅 demo JWT) -> $(status -X DELETE -H "Authorization: Bearer $ACCESS" "$BASE/api/users/1")"
echo "POST /api/platform/tenants (仅 demo JWT) -> $(status -X POST -H "Authorization: Bearer $ACCESS" -H 'Content-Type: application/json' -d '{}' "$BASE/api/platform/tenants")"
echo "GET /api/platform/tenants (错误管理令牌) -> $(status -H 'X-Demo-Admin-Token: wrong' "$BASE/api/platform/tenants")"
echo "GET /api/platform/tenants (有效管理令牌) -> $(status -H "X-Demo-Admin-Token: $ADMIN_TOKEN" "$BASE/api/platform/tenants")"
echo "GET /api/users (JWT + 伪造 X-Tenant-Id) -> $(status -H "Authorization: Bearer $ACCESS" -H 'X-Tenant-Id: T-OTHER' "$BASE/api/users")"

section "7. 网关安全头与 CORS 白名单"
curl -sS -D - -o /dev/null "$BASE/" | grep -iE "^(X-Content-Type-Options|X-Frame-Options|Referrer-Policy|Content-Security-Policy|Permissions-Policy|Server):"
echo "CORS allowed origin: $(curl -sS -D - -o /dev/null -H 'Origin: https://eldercare.0520888.xyz' "$BASE/api/system/ping" | grep -i '^Access-Control-Allow-Origin:' | tr -d '\r')"
echo "CORS disallowed origin header count: $(curl -sS -D - -o /dev/null -H 'Origin: https://evil.example.com' "$BASE/api/system/ping" | grep -ic '^Access-Control-Allow-Origin:')"

section "8. 限流触发 429（网关写接口连续 20 次）"
CODES=""
for i in $(seq 1 20); do
  CODES="$CODES $(curl -sS -o /dev/null -w '%{http_code}' -X POST -H "X-Forwarded-For: $TEST_IP" -H "Authorization: Bearer $ACCESS" \
    -H 'Content-Type: application/json' -d '{"text":"血压","elderUserId":1,"mode":"rule"}' "$BASE/api/voice/query")"
done
echo "statuses:$CODES"
echo "429 count: $(echo "$CODES" | tr ' ' '\n' | grep -c '^429$' || true)"

section "9. 内部端口回环绑定（lsof）"
lsof -nP -iTCP -sTCP:LISTEN | grep -E ':(3307|6380|8081|8083|18090|18088|18830)\b'
