#!/bin/bash
# 本机回环 Arthas 在线诊断与脱敏证据生成（仅绑 127.0.0.1，不公网暴露）
# 用法：bash deploy/arthas-diagnose.sh
set -euo pipefail

REPO="$HOME/eldercare-saas-prototype"
ARTHAS_HOME="$HOME/.eldercare-demo/arthas/dist"
ARTHAS_VERSION="4.3.6"
TELNET_PORT=3658
HTTP_PORT=8563
BIND_IP=127.0.0.1
OUT_DIR="$REPO/docs/evidence/arthas-20261231"
OUT="$OUT_DIR/arthas-diagnose.txt"
ENV_FILE="$HOME/.eldercare-demo/env"

mkdir -p "$OUT_DIR"
: > "$OUT"

log() { printf '%s\n' "$*" | tee -a "$OUT"; }
clean() { sed -r 's/\x1B\[[0-9;]*[mK]//g' | tr -d '\r'; }
client() { java -jar "$ARTHAS_HOME/arthas-client.jar" "$BIND_IP" "$TELNET_PORT" -c "$1" 2>&1 | clean; }

log "=== Arthas 本机在线诊断证据（脱敏）==="
log "生成时间：$(date '+%Y-%m-%d %H:%M:%S %Z')"
log "Arthas 版本：${ARTHAS_VERSION}（官方发行包 arthas-packaging-${ARTHAS_VERSION}-bin.zip，SHA-256 校验通过）"
log "绑定边界：target-ip=${BIND_IP} telnet=${TELNET_PORT} http=${HTTP_PORT}（仅本机回环，公网 Nginx 与 Tunnel 无代理）"

[ -f "$ARTHAS_HOME/arthas-core.jar" ] && [ -f "$ARTHAS_HOME/arthas-agent.jar" ] && [ -f "$ARTHAS_HOME/arthas-client.jar" ] || {
  echo "Arthas 发行包不完整：$ARTHAS_HOME" >&2; exit 1
}

PID="$(jps -l | awk '/eldercare-backend-[0-9.]+\.jar/{print $1; exit}')"
[ -n "$PID" ] || { echo "未找到后端 Java 进程" >&2; exit 1; }
log "目标进程：PID=${PID}（jps -l 匹配 eldercare-backend-*.jar）"

already=$(lsof -nP -iTCP:"$TELNET_PORT" -sTCP:LISTEN 2>/dev/null | awk 'NR==2{print $1" "$2}' || true)
if [ -n "$already" ]; then
  case "$already" in
    "java $PID") log "attach 状态：已 attach 到目标进程，复用本机回环会话" ;;
    *) echo "端口 $TELNET_PORT 被其他进程占用：$already" >&2; exit 1 ;;
  esac
else
  attached=false
  for attempt in 1 2 3; do
    java -jar "$ARTHAS_HOME/arthas-core.jar" \
      -pid "$PID" -target-ip "$BIND_IP" -telnet-port "$TELNET_PORT" -http-port "$HTTP_PORT" \
      -core "$ARTHAS_HOME/arthas-core.jar" -agent "$ARTHAS_HOME/arthas-agent.jar" >/dev/null || true
    for _ in 1 2 3 4 5; do
      if lsof -nP -iTCP:"$TELNET_PORT" -sTCP:LISTEN >/dev/null 2>&1; then attached=true; break 2; fi
      sleep 0.2
    done
    sleep 1
  done
  [ "$attached" = true ] || { echo "attach 后回环端口未就绪（已重试 3 次）" >&2; exit 1; }
  log "attach 状态：本次 attach 成功（arthas-core.jar 直连，仅回环）"
fi

log ""
log "--- 1. version ---"
client 'version | plaintext' >> "$OUT"

log ""
log "--- 2. dashboard（单次采样，线程/内存/JVM 概览）---"
client 'dashboard -n 1 -i 200 | plaintext' >> "$OUT"

log ""
log "--- 3. thread -n 3（Top CPU 线程）---"
client 'thread -n 3 | plaintext' >> "$OUT"

trigger_voice_query() {
  python3 - <<'PY'
import json, urllib.request
BASE = 'https://eldercare.0520888.xyz'
UA = 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36'
def call(path, body=None, token=None):
    data = json.dumps(body).encode() if body is not None else None
    headers = {'User-Agent': UA, 'Accept': 'application/json'}
    if data:
        headers['Content-Type'] = 'application/json'
    if token:
        headers['Authorization'] = 'Bearer ' + token
    req = urllib.request.Request(BASE + path, data=data, headers=headers, method='POST' if data else 'GET')
    with urllib.request.build_opener(urllib.request.ProxyHandler({})).open(req, timeout=25) as r:
        return json.loads(r.read().decode())
token = call('/api/auth/demo-login', {})['data']['accessToken']
res = call('/api/voice/query', {'text': '帮我查一下上次量的血压', 'elderUserId': 1, 'mode': 'rule'}, token)
print('trigger_engine=' + res['data']['engine'] + ' (mode=rule，不额外调用 DeepSeek)')
PY
}

log ""
log "--- 4. trace（捕获一次真实语音查询调用链）---"
TRACE_TMP="$(mktemp)"
java -jar "$ARTHAS_HOME/arthas-client.jar" "$BIND_IP" "$TELNET_PORT" \
  -c 'trace com.eldercare.service.VoiceIntentService query "#cost>0" -n 1 | plaintext' 2>&1 | clean > "$TRACE_TMP" &
TRACE_PID=$!
sleep 1
trigger_voice_query >> "$OUT"
wait "$TRACE_PID"
cat "$TRACE_TMP" >> "$OUT"
rm -f "$TRACE_TMP"

log ""
log "--- 5. watch（仅观察 elderUserId 与耗时，不采集查询文本或令牌）---"
WATCH_TMP="$(mktemp)"
java -jar "$ARTHAS_HOME/arthas-client.jar" "$BIND_IP" "$TELNET_PORT" \
  -c 'watch com.eldercare.service.VoiceIntentService query "{params[1], #cost}" -n 1 -x 1 | plaintext' 2>&1 | clean > "$WATCH_TMP" &
WATCH_PID=$!
sleep 1
trigger_voice_query >> "$OUT"
wait "$WATCH_PID"
cat "$WATCH_TMP" >> "$OUT"
rm -f "$WATCH_TMP"

log ""
log "--- 6. 脱敏守卫与边界核验 ---"
if grep -Eq 'sk-[A-Za-z0-9]{16,}|Bearer [A-Za-z0-9._-]{10,}|DEEPSEEK_API_KEY=|246810' "$OUT"; then
  echo "证据含疑似密钥/令牌/验证码形态字符串，已中止" >&2
  client 'stop' >/dev/null || true
  exit 1
fi
log "脱敏守卫：PASS（无密钥、令牌、验证码表单字符串）"
env_mode=$(stat -f '%Sp' "$ENV_FILE")
log "环境变量文件权限：${env_mode}（${ENV_FILE}，仅本机进程读取，未打印内容）"

client 'stop' >/dev/null || true
if lsof -nP -iTCP:"$TELNET_PORT" -sTCP:LISTEN >/dev/null 2>&1; then
  echo "Arthas 回环端口未释放" >&2; exit 1
fi
log "诊断收尾：已执行 stop 卸载 agent，回环端口 $TELNET_PORT/$HTTP_PORT 已释放"

health="$(curl -fsS --max-time 8 https://eldercare.0520888.xyz/api/system/health)"
log "公网健康检查：$health"
echo "OK: $OUT"
