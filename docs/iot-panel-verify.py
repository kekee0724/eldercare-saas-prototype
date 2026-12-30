#!/usr/bin/env python3
"""补充 13 控制面板联调证据采集（真后端 + MySQL + Redis + MQTT Broker）。

用法：cd /Users/xiaole/eldercare-saas-prototype && python3 docs/iot-panel-verify.py
证据输出：docs/iot-panel-evidence.txt
"""
import datetime
import json
import os
import sys
import threading
import time
import urllib.request

sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..", "iot-simulator"))
import mqtt_client

SIM = "http://127.0.0.1:8090"
OUT = os.path.join(os.path.dirname(__file__), "iot-panel-evidence.txt")
lines = []


def emit(title, obj):
    lines.append("=== %s (%s) ===" % (title, datetime.datetime.now().strftime("%H:%M:%S")))
    lines.append(json.dumps(obj, ensure_ascii=False, indent=2))
    lines.append("")


def get(path):
    with urllib.request.urlopen(SIM + path, timeout=10) as r:
        return json.load(r)


def post(path, body):
    req = urllib.request.Request(SIM + path, data=json.dumps(body, ensure_ascii=False).encode("utf-8"),
                                 method="POST", headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(req, timeout=15) as r:
        return json.load(r)


cfg = get("/api/panel/config")
emit("1. 面板配置 /api/panel/config（老人/设备目录 + 异常值预设 + 阈值）", {
    "elders": [(e["id"], e["name"], e["contactCode"]) for e in cfg["elders"]],
    "devices": cfg["devices"],
    "presets": ["%s %s/%s/%s" % (p["label"], p["systolic"], p["diastolic"], p["heartRate"]) for p in cfg["presets"]],
    "thresholds": cfg["thresholds"],
    "honestNote": cfg["honestNote"],
})

# 订阅所选第二台设备的 MQTT 上报与对应家属告警主题
mqtt_received = []
def watch():
    mqtt_received.extend(mqtt_client.subscribe_once(
        "127.0.0.1", 1883,
        ["eldercare/device/BP-DEMO-002/blood-pressure", "eldercare/alert/5"],
        timeout=4))
sub = threading.Thread(target=watch, daemon=True)
sub.start()
time.sleep(0.4)

report = post("/api/device/report", {
    "deviceId": "BP-DEMO-002", "elderUserId": 4, "model": "DEMO-BP-200",
    "systolic": 182, "diastolic": 112, "heartRate": 112, "protocol": "MQTT",
})
emit("2. 自定义老人#4 + 设备 BP-DEMO-002 危急预设 182/112/112 经 MQTT 上报", {
    "protocol": report.get("protocol"), "mqttTopic": report.get("mqttTopic"),
    "published": report.get("published"),
    "alert": report.get("alert"),
    "latestBloodPressure": report.get("latestBloodPressure"),
})

sub.join(timeout=6)
emit("3. MQTT 订阅端实收（最小 Broker 向家属 #5 广播告警）", {
    "received": [{"topic": m["topic"], "payload": json.loads(m["payload"])} for m in mqtt_received],
    "channelNote": "告警仅站内通知记录 + MQTT 主题广播，未接短信/APP 推送",
})

voice = post("/api/voice/query", {"text": "帮我查一下上次量的血压", "elderUserId": 4, "mode": "rule"})
emit("4. 语音查询老人#4 读到新血压（同源代理 /api/voice/query）", voice["data"])

status = get("/api/device/status?familyUserId=5&elderUserId=4")
emit("5. 设备在线状态与家属 #5 站内通知", {
    "devices": status["devices"],
    "familyNotifications": status["familyNotifications"][:3],
})

with open(OUT, "w", encoding="utf-8") as f:
    f.write("\n".join(lines))
print("saved", OUT)
