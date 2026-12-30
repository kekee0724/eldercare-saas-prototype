#!/usr/bin/env bash
# 一键模拟 IoT 设备上报 → 语音查询读到新血压 → 家属站内通知记录
set -euo pipefail
SIM="${IOT_SIM_URL:-http://127.0.0.1:8090}"
SYS="${1:-152}"
DIA="${2:-96}"
HR="${3:-88}"
curl -sf -X POST "$SIM/api/demo/one-click" \
  -H 'Content-Type: application/json' \
  -d "{\"systolic\":$SYS,\"diastolic\":$DIA,\"heartRate\":$HR}" \
  | python3 -m json.tool
