#!/usr/bin/env python3
"""Python 辅助工具：血压/多指标 Mock 上报 + 最新缓存与历史读回校验。

用法：
  python3 scripts/python/mock_health_report.py
  python3 scripts/python/mock_health_report.py --metric BLOOD_PRESSURE --systolic 132 --diastolic 82
  python3 scripts/python/mock_health_report.py --gateway http://127.0.0.1:18090 --protocol MQTT

默认上报空腹血糖 6.2 mmol/L，避免覆盖血压基线 138/86。
模拟测量·演示数据·非医疗诊断。
"""

import argparse
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from common import (  # noqa: E402
    BASE, ELDER_USER_ID, Checker, demo_login, expected_text,
    request_json, validate_metric,
)

DEFAULTS = {
    "BLOOD_PRESSURE": {"systolic": 132, "diastolic": 82, "heartRate": 74},
    "BLOOD_GLUCOSE": {"glucoseValue": 6.2, "glucoseContext": "FASTING"},
    "BLOOD_OXYGEN": {"spo2": 97},
    "BODY_TEMPERATURE": {"temperature": 36.6},
    "HEART_RATE": {"heartRate": 72},
}


def parse_args():
    p = argparse.ArgumentParser(description="血压/多指标 Mock 上报与读回校验")
    p.add_argument("--metric", default="BLOOD_GLUCOSE", choices=list(DEFAULTS.keys()))
    p.add_argument("--systolic", type=int)
    p.add_argument("--diastolic", type=int)
    p.add_argument("--heart-rate", type=int)
    p.add_argument("--glucose", type=float)
    p.add_argument("--glucose-context", choices=["FASTING", "POSTPRANDIAL"])
    p.add_argument("--spo2", type=int)
    p.add_argument("--temperature", type=float)
    p.add_argument("--gateway", help="可选 IoT 网关地址，如 http://127.0.0.1:18090")
    p.add_argument("--protocol", default="HTTP", choices=["HTTP", "MQTT"])
    p.add_argument("--output", help="证据输出路径")
    return p.parse_args()


def main():
    args = parse_args()
    values = dict(DEFAULTS[args.metric])
    mapping = {
        "systolic": args.systolic, "diastolic": args.diastolic,
        "heartRate": args.heart_rate, "glucoseValue": args.glucose,
        "glucoseContext": args.glucose_context, "spo2": args.spo2,
        "temperature": args.temperature,
    }
    for key, val in mapping.items():
        if val is not None:
            values[key] = val
    validate_metric(args.metric, values)

    gw = args.gateway
    out = args.output or (
        "docs/evidence/scripts-tooling-20261231/python-mock-report-gateway.txt"
        if gw else "docs/evidence/scripts-tooling-20261231/python-mock-report.txt"
    )
    c = Checker("Python 辅助多指标 Mock 上报运行证据", base=gw or BASE)
    elder_token, staff_token = demo_login()
    expect = expected_text(args.metric, values)

    reading = {"deviceId": "DEMO-MULTI-001", "elderUserId": ELDER_USER_ID,
               "recordType": args.metric, "protocol": args.protocol if gw else "HTTP"}
    reading.update(values)

    if gw:
        status, body = request_json("POST", "/api/device/report", reading, base=gw)
        ok_report = status == 200 and body.get("protocol") == args.protocol
        detail = f"topic={(body or {}).get('mqttTopic', '-')}"
        c.ok(ok_report, f"POST 网关 /api/device/report 上报 {args.metric} → 200", detail)
    else:
        status, body = request_json("POST", "/api/iot/readings", reading, staff_token)
        c.ok(status == 200 and (body or {}).get("code") == 0,
             f"POST /api/iot/readings 上报 {args.metric} → 200", f"value={expect}")

    status, latest = request_json(
        "GET", f"/api/health/elder/{ELDER_USER_ID}/latest?recordType={args.metric}", token=elder_token
    )
    data = (latest or {}).get("data") or {}
    field = {
        "BLOOD_PRESSURE": "systolic", "BLOOD_GLUCOSE": "glucoseValue",
        "BLOOD_OXYGEN": "spo2", "BODY_TEMPERATURE": "temperature", "HEART_RATE": "heartRate",
    }[args.metric]
    if args.metric == "BLOOD_PRESSURE":
        cached_text = f"{data.get('systolic')}/{data.get('diastolic')}"
    elif args.metric in ("BLOOD_GLUCOSE", "BODY_TEMPERATURE"):
        cached_text = f"{float(data[field]):.1f}" if data.get(field) is not None else ""
    else:
        cached_text = str(data.get(field))
    c.ok(status == 200 and cached_text == expect,
        f"最新缓存读到 {args.metric} = {expect}", f"readback={cached_text}")

    status, hist = request_json(
        "GET", f"/api/health/records?elderUserId={ELDER_USER_ID}&recordType={args.metric}", token=elder_token
    )
    c.ok(status == 200 and isinstance((hist or {}).get("data"), list) and len(hist["data"]) >= 1,
        f"{args.metric} 历史记录可读", f"{len((hist or {}).get('data') or [])} 条")

    status, bp = request_json(
        "GET", f"/api/health/elder/{ELDER_USER_ID}/latest?recordType=BLOOD_PRESSURE", token=elder_token
    )
    bp_data = (bp or {}).get("data") or {}
    if args.metric == "BLOOD_PRESSURE":
        c.ok(status == 200 and str(bp_data.get("systolic")) == str(values["systolic"])
             and str(bp_data.get("diastolic")) == str(values["diastolic"]),
             "血压上报读回与输入一致", f"{bp_data.get('systolic')}/{bp_data.get('diastolic')}")
    else:
        c.ok(status == 200 and bp_data.get("systolic") == 138 and bp_data.get("diastolic") == 86,
            "血压基线 138/86 未被多指标上报覆盖")
    c.save(out)


if __name__ == "__main__":
    main()
