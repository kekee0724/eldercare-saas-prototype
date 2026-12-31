#!/usr/bin/env python3
"""Python 辅助脚本共享工具：真实公网接口访问、演示登录、范围校验与脱敏断言。

定位：辅助联调与数据校验工具，复用主系统真实接口，不冒充生产业务系统。
脱敏：绝不打印令牌、验证码、Cookie 或任何真实个人信息。
"""

import http.client
import json
import os
import urllib.error
import urllib.request
from pathlib import Path

BASE = os.environ.get("ELDERCARE_BASE", "https://eldercare.0520888.xyz")
# 默认直连公网接口，避免宿主代理环境变量干扰本地联调；如确需走系统代理设 ELDERCARE_USE_PROXY=1
OPENER = urllib.request.build_opener(
    urllib.request.ProxyHandler(None if os.environ.get("ELDERCARE_USE_PROXY") == "1" else {})
)
USER_AGENT = "Mozilla/5.0 (compatible; EldercareAuxTool/1.0; +https://eldercare.0520888.xyz)"
AUTH_PHONE = "13800000001"
DEMO_TENANT = "T-DEMO-001"
ELDER_USER_ID = 1

METRIC_FIELDS = {
    "BLOOD_PRESSURE": ("systolic", "diastolic", "heartRate"),
    "BLOOD_GLUCOSE": ("glucoseValue", "glucoseContext"),
    "BLOOD_OXYGEN": ("spo2",),
    "BODY_TEMPERATURE": ("temperature",),
    "HEART_RATE": ("heartRate",),
}


def request_json(method, path, body=None, token=None, base=BASE, timeout=30, retries=3):
    """调用 JSON 接口，返回 (status, dict|None)；对偶发分块截断重试一次。"""
    headers = {"Accept": "application/json", "User-Agent": USER_AGENT}
    data = None
    if body is not None:
        data = json.dumps(body, ensure_ascii=False).encode("utf-8")
        headers["Content-Type"] = "application/json"
    if token:
        headers["Authorization"] = "Bearer " + token
    req = urllib.request.Request(base + path, data=data, headers=headers, method=method)
    for attempt in range(retries):
        try:
            with OPENER.open(req, timeout=timeout) as resp:
                try:
                    raw = resp.read()
                except http.client.IncompleteRead as err:
                    raw = err.partial
                return resp.status, json.loads(raw.decode("utf-8"))
        except (http.client.IncompleteRead, ConnectionError, TimeoutError, urllib.error.URLError, json.JSONDecodeError):
            if attempt == retries - 1:
                raise
        except urllib.error.HTTPError as err:
            try:
                raw = err.read().decode("utf-8", errors="replace")
            except (http.client.IncompleteRead, OSError):
                raw = ""
            try:
                return err.code, json.loads(raw)
            except json.JSONDecodeError:
                return err.code, {"raw": raw[:200]}


def demo_login():
    """获取设备演示身份令牌，仅存内存、不打印。
    使用设备演示身份而非验证码登录，避免辅助工具频繁重跑触发主系统 60 秒 3 次发码限流；
    手机号预绑定与发码链路由 deploy/verify-final-release.mjs 全量覆盖。"""
    status, staff = request_json("POST", "/api/auth/demo-login", {})
    if status != 200 or not (staff or {}).get("data", {}).get("accessToken"):
        raise RuntimeError("设备上报演示身份获取失败")
    token = staff["data"]["accessToken"]
    return token, token


def validate_metric(record_type, values):
    """按后端同一口径做范围校验，非法值直接拒绝，不发送到主系统。"""
    if record_type not in METRIC_FIELDS:
        raise ValueError("不支持的指标枚举: " + record_type)
    v = values
    if record_type == "BLOOD_PRESSURE":
        if not (70 <= int(v["systolic"]) <= 250 and 40 <= int(v["diastolic"]) <= 180):
            raise ValueError("血压超出范围：收缩压 70-250，舒张压 40-180")
        if v.get("heartRate") is not None and not (30 <= int(v["heartRate"]) <= 220):
            raise ValueError("心率超出范围：30-220")
    elif record_type == "BLOOD_GLUCOSE":
        if not (1.0 <= float(v["glucoseValue"]) <= 30.0):
            raise ValueError("血糖超出范围：1.0-30.0 mmol/L")
        if v.get("glucoseContext") not in ("FASTING", "POSTPRANDIAL"):
            raise ValueError("血糖场景需为 FASTING 或 POSTPRANDIAL")
    elif record_type == "BLOOD_OXYGEN":
        if not (50 <= int(v["spo2"]) <= 100):
            raise ValueError("血氧超出范围：50-100 %")
    elif record_type == "BODY_TEMPERATURE":
        if not (34.0 <= float(v["temperature"]) <= 42.0):
            raise ValueError("体温超出范围：34.0-42.0 ℃")
    elif record_type == "HEART_RATE":
        if not (30 <= int(v["heartRate"]) <= 220):
            raise ValueError("心率超出范围：30-220 次/分")
    return True


def expected_text(record_type, values):
    if record_type == "BLOOD_PRESSURE":
        return f"{values['systolic']}/{values['diastolic']}"
    if record_type == "BLOOD_GLUCOSE":
        return f"{float(values['glucoseValue']):.1f}"
    if record_type == "BLOOD_OXYGEN":
        return str(int(values["spo2"]))
    if record_type == "BODY_TEMPERATURE":
        return f"{float(values['temperature']):.1f}"
    return str(int(values["heartRate"]))


class Checker:
    def __init__(self, title, base=BASE):
        self.lines = [
            title + "（脱敏，2026-12-31）",
            f"Base: {base}",
            "定位: 辅助联调与数据校验工具，复用主系统真实公网接口；模拟测量·演示数据·非医疗诊断。",
            "",
        ]
        self.passed = 0

    def ok(self, cond, label, detail=""):
        if not cond:
            raise AssertionError(label + (" | " + detail if detail else ""))
        self.passed += 1
        line = f"[PASS {self.passed:02d}] {label}" + (f" | {detail}" if detail else "")
        self.lines.append(line)
        print(line)

    def save(self, path):
        target = Path(path)
        target.parent.mkdir(parents=True, exist_ok=True)
        self.lines.append("")
        self.lines.append(
            f"结论: PASS — {self.passed} 项辅助校验全部通过（不含令牌/验证码/Cookie）。"
        )
        target.write_text("\n".join(self.lines) + "\n", encoding="utf-8")
        print(f"证据已写入: {path}")
