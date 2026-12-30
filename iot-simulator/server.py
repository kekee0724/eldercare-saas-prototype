#!/usr/bin/env python3
"""IoT 服务端模拟器（纯 Python 标准库，零外部依赖）。

同时提供：
  1) 内嵌最小 MQTT 3.1.1 Broker（默认 1883）：接收血压计 MQTT 上报与心跳，向订阅者广播告警；
  2) HTTP 设备接入 + 大字控制台（默认 8090）：HTTP 上报/心跳/状态/一键演示；
  3) 与真实 Spring Boot 后端（8081）联调：复用 /api/iot/*、/api/voice/query、/api/notifications。

诚实边界：站内通知记录仅落 MySQL notification 表，不发送短信/APP 推送；
MQTT Broker 为演示级最小实现，非 EMQX/Mosquitto 生产 Broker；阈值为演示规则，非医疗诊断。
"""
import argparse
import datetime
import json
import os
import socket
import struct
import threading
import urllib.error
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

import mqtt_client

BACKEND = os.environ.get("ELDERCARE_BACKEND", "http://127.0.0.1:8081")
DEVICE_ID = os.environ.get("IOT_DEVICE_ID", "BP-DEMO-001")
ELDER_USER_ID = int(os.environ.get("IOT_ELDER_USER_ID", "1"))
MODEL = os.environ.get("IOT_DEVICE_MODEL", "DEMO-BP-100")
MQTT_HOST = os.environ.get("IOT_MQTT_HOST", "127.0.0.1")
ALERT_HIGH_SYS = int(os.environ.get("IOT_HIGH_SYSTOLIC", "140"))
ALERT_HIGH_DIA = int(os.environ.get("IOT_HIGH_DIASTOLIC", "90"))

CLIENTS = {}          # addr -> set(subscription topics)
CLIENTS_LOCK = threading.Lock()
EVENTS = []           # 最近设备事件，供控制台展示
EVENTS_LOCK = threading.Lock()


def log_event(kind, detail):
    with EVENTS_LOCK:
        EVENTS.append({"time": datetime.datetime.now().strftime("%H:%M:%S"),
                       "kind": kind, "detail": detail})
        del EVENTS[:-20]


def backend_request(method, path, body=None, timeout=10):
    data = json.dumps(body, ensure_ascii=False).encode("utf-8") if body is not None else None
    req = urllib.request.Request(BACKEND + path, data=data, method=method,
                                 headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return json.load(r)


def topic_matches(sub, topic):
    sp, tp = sub.split("/"), topic.split("/")
    for i, part in enumerate(sp):
        if part == "#":
            return True
        if i >= len(tp):
            return False
        if part != "+" and part != tp[i]:
            return False
    return len(sp) == len(tp)


def mqtt_broadcast(topic, payload):
    """向已订阅匹配主题的 MQTT 客户端推送 QoS0 PUBLISH。"""
    packet = mqtt_client.make_publish(topic, json.dumps(payload, ensure_ascii=False).encode("utf-8"))
    with CLIENTS_LOCK:
        targets = [(conn, subs) for conn, subs in CLIENTS.items()
                   if any(topic_matches(s, topic) for s in subs)]
    for conn, _ in targets:
        try:
            conn.sendall(packet)
        except OSError:
            with CLIENTS_LOCK:
                CLIENTS.pop(conn, None)


def handle_device_heartbeat(payload, protocol):
    body = {"deviceId": payload.get("deviceId", DEVICE_ID),
            "elderUserId": payload.get("elderUserId", ELDER_USER_ID),
            "deviceType": "BLOOD_PRESSURE_MONITOR", "model": payload.get("model", MODEL)}
    res = backend_request("POST", "/api/iot/heartbeat", body)
    log_event("heartbeat", "%s device=%s online=%s" % (protocol, body["deviceId"], res["data"]["online"]))
    return res


def handle_device_reading(payload, protocol):
    body = {
        "deviceId": payload.get("deviceId", DEVICE_ID),
        "elderUserId": payload.get("elderUserId", ELDER_USER_ID),
        "systolic": int(payload["systolic"]),
        "diastolic": int(payload["diastolic"]),
        "heartRate": payload.get("heartRate"),
        "measuredAt": payload.get("measuredAt"),
        "protocol": protocol,
        "model": payload.get("model", MODEL),
    }
    res = backend_request("POST", "/api/iot/readings", body)
    data = res["data"]
    alert = data.get("alert")
    if alert:
        for fid in alert.get("familyUserIds", []):
            mqtt_broadcast("eldercare/alert/%s" % fid, {
                "alertType": alert["alertType"], "severity": alert["severity"],
                "title": alert["title"], "content": alert["content"],
                "familyUserId": fid, "notificationIds": alert["notificationIds"],
                "channel": "in-app-notification-record-only",
            })
    log_event("reading", "%s %s/%s mmHg alert=%s" % (
        protocol, body["systolic"], body["diastolic"], alert["alertType"] if alert else "NONE"))
    return res


def handle_mqtt_topic(topic, payload):
    parts = topic.split("/")
    if len(parts) == 4 and parts[0] == "eldercare" and parts[1] == "device":
        if parts[3] == "heartbeat":
            return handle_device_heartbeat(payload, "MQTT")
        if parts[3] == "blood-pressure":
            return handle_device_reading(payload, "MQTT")
    return None


def mqtt_broker_loop(host, port):
    srv = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    srv.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    srv.bind((host, port))
    srv.listen(32)
    log_event("broker", "minimal MQTT 3.1.1 broker listening on %s:%s" % (host, port))
    while True:
        conn, addr = srv.accept()
        threading.Thread(target=mqtt_client_session, args=(conn, addr), daemon=True).start()


def mqtt_client_session(conn, addr):
    conn.settimeout(120)
    subs = set()
    with CLIENTS_LOCK:
        CLIENTS[conn] = subs
    try:
        while True:
            ptype, flags, body = mqtt_client.read_packet(conn)
            if ptype == 1:  # CONNECT -> CONNACK
                conn.sendall(bytes([0x20, 0x02, 0x00, 0x00]))
            elif ptype == 8:  # SUBSCRIBE -> SUBACK
                pid = struct.unpack("!H", body[:2])[0]
                pos = 2
                while pos < len(body):
                    tlen = struct.unpack("!H", body[pos:pos + 2])[0]
                    pos += 2
                    subs.add(body[pos:pos + tlen].decode("utf-8"))
                    pos += tlen + 1
                conn.sendall(bytes([0x90, 0x03]) + struct.pack("!H", pid) + bytes([0x00]))
            elif ptype == 3:  # PUBLISH
                qos = (flags >> 1) & 0x03
                pos = 0
                tlen = struct.unpack("!H", body[pos:pos + 2])[0]
                pos += 2
                topic = body[pos:pos + tlen].decode("utf-8")
                pos += tlen
                pid = None
                if qos == 1:
                    pid = struct.unpack("!H", body[pos:pos + 2])[0]
                    pos += 2
                raw = body[pos:].decode("utf-8", errors="replace")
                try:
                    payload = json.loads(raw) if raw else {}
                except json.JSONDecodeError:
                    payload = {"raw": raw}
                # 设备上报/心跳在线程中转发到后端，避免阻塞订阅分发
                threading.Thread(target=handle_mqtt_topic, args=(topic, payload), daemon=True).start()
                if pid is not None:
                    conn.sendall(bytes([0x40, 0x02]) + struct.pack("!H", pid))
            elif ptype == 12:  # PINGREQ
                conn.sendall(bytes([0xD0, 0x00]))
            elif ptype == 14:  # DISCONNECT
                break
    except (ConnectionError, OSError, ValueError):
        pass
    finally:
        with CLIENTS_LOCK:
            CLIENTS.pop(conn, None)
        try:
            conn.close()
        except OSError:
            pass


def generate_measured_at():
    return datetime.datetime.now().strftime("%Y-%m-%d %H:%M:%S")


def one_click_demo(systolic=152, diastolic=96, heart_rate=88):
    """一键：心跳 → MQTT 上报异常血压 → 语音查询读到新血压 → 家属站内通知。"""
    hb = handle_device_heartbeat({"deviceId": DEVICE_ID, "elderUserId": ELDER_USER_ID}, "HTTP")
    reading = {"deviceId": DEVICE_ID, "elderUserId": ELDER_USER_ID,
               "systolic": systolic, "diastolic": diastolic, "heartRate": heart_rate,
               "measuredAt": generate_measured_at(), "model": MODEL}
    mqtt_client.publish(MQTT_HOST, MQTT_PORT,
                        "eldercare/device/%s/blood-pressure" % DEVICE_ID, reading)
    # 给 broker 一点时间完成转发到后端
    import time
    time.sleep(0.35)
    voice = backend_request("POST", "/api/voice/query", {
        "text": "帮我查一下上次量的血压", "elderUserId": ELDER_USER_ID, "mode": "rule"})
    notes = backend_request("GET", "/api/notifications?familyUserId=2")
    return {
        "flow": "heartbeat(HTTP) -> blood-pressure(MQTT) -> backend /api/iot/readings -> Redis cache -> /api/voice/query -> notification",
        "heartbeat": hb["data"],
        "reported": reading,
        "voice": voice["data"],
        "latestBloodPressure": backend_request("GET", "/api/health/elder/%s/latest-blood-pressure" % ELDER_USER_ID)["data"],
        "familyNotificationsTop3": notes["data"][:3],
        "honestNote": "站内通知仅落 MySQL notification 表，未发送短信/APP 推送；MQTT Broker 为演示级最小实现。",
    }


CONSOLE_HTML = """<!DOCTYPE html>
<html lang="zh-CN"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>IoT 服务端模拟器 · 血压计接入</title>
<style>
body{margin:0;background:#f5f7fb;color:#17243a;font:18px/1.6 -apple-system,"PingFang SC",sans-serif}
.wrap{max-width:960px;margin:0 auto;padding:24px}
.card{background:#fff;border:1px solid #dde4ef;border-radius:14px;padding:20px;margin-bottom:16px}
h1{font-size:1.5em;margin:0 0 6px}h2{font-size:1.15em;margin:0 0 10px}
.badge{display:inline-block;background:#fef3c7;color:#92400e;border-radius:999px;padding:3px 12px;font-size:.8em;font-weight:700}
button{font:inherit;font-size:1em;padding:14px 20px;border:0;border-radius:12px;background:#1e64d8;color:#fff;cursor:pointer;margin:6px 6px 6px 0}
button.gray{background:#eef2f7;color:#334155}button.green{background:#0f8a5f}
input{font:inherit;font-size:1em;padding:10px;width:110px;border:1px solid #cbd5e1;border-radius:8px}
pre{background:#0f172a;color:#e2e8f0;border-radius:10px;padding:14px;overflow:auto;font-size:.82em;white-space:pre-wrap}
.muted{color:#5c6c85;font-size:.86em}
</style></head><body><div class="wrap">
<div class="card"><h1>IoT 服务端模拟器 · 血压计接入</h1>
<span class="badge">只读演示？否：本模拟器会向本地后端写入演示数据</span>
<p class="muted">设备 BP-DEMO-001（演示老人甲）· 支持 MQTT 1883 + HTTP 8090 双协议 · 数据全部虚构</p></div>
<div class="card"><h2>一键演示</h2>
<p>点击后：设备心跳 → MQTT 上报血压 152/96 → 后端写 MySQL + 刷新 Redis → 语音查询读到新血压 → 家属站内通知记录。</p>
<button class="green" id="oneClick">一键模拟设备上报并语音查询</button>
<button class="gray" id="heartbeat">仅发送心跳</button>
<button id="normal">HTTP 正常上报 128/82</button>
<button id="mqtt">MQTT 上报 152/96</button>
<p class="muted">自定义收缩压 <input type="number" id="sys" value="152"> 舒张压 <input type="number" id="dia" value="96">
<button class="gray" id="custom">MQTT 上报自定义值</button></p></div>
<div class="card"><h2>设备在线状态与家属通知</h2><pre id="status">加载中…</pre></div>
<div class="card"><h2>最近一次操作结果</h2><pre id="result">点击上方按钮查看结果</pre></div>
<div class="card"><h2>设备事件流</h2><pre id="events">—</pre></div>
</div><script>
const show=(id,obj)=>document.getElementById(id).textContent=typeof obj==='string'?obj:JSON.stringify(obj,null,2);
async function post(path,body){const r=await fetch(path,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(body||{})});return r.json()}
async function refresh(){show('status',await (await fetch('/api/device/status')).json());show('events',await (await fetch('/api/events')).json())}
document.getElementById('oneClick').onclick=async()=>{show('result',await post('/api/demo/one-click',{systolic:152,diastolic:96,heartRate:88}));refresh()};
document.getElementById('heartbeat').onclick=async()=>{show('result',await post('/api/device/heartbeat',{}));refresh()};
document.getElementById('normal').onclick=async()=>{show('result',await post('/api/device/report',{systolic:128,diastolic:82,protocol:'HTTP'}));refresh()};
document.getElementById('mqtt').onclick=async()=>{show('result',await post('/api/device/report',{systolic:152,diastolic:96,protocol:'MQTT'}));refresh()};
document.getElementById('custom').onclick=async()=>{show('result',await post('/api/device/report',{systolic:Number(document.getElementById('sys').value),diastolic:Number(document.getElementById('dia').value),protocol:'MQTT'}));refresh()};
refresh();setInterval(refresh,6000);
</script></body></html>"""


class Handler(BaseHTTPRequestHandler):
    def _json(self, code, obj):
        raw = json.dumps(obj, ensure_ascii=False).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(raw)))
        self.end_headers()
        self.wfile.write(raw)

    def _body(self):
        n = int(self.headers.get("Content-Length", "0"))
        if n == 0:
            return {}
        return json.loads(self.rfile.read(n).decode("utf-8"))

    def do_GET(self):
        path = self.path.split("?")[0]
        try:
            if path == "/" or path == "/index.html":
                raw = CONSOLE_HTML.encode("utf-8")
                self.send_response(200)
                self.send_header("Content-Type", "text/html; charset=utf-8")
                self.send_header("Content-Length", str(len(raw)))
                self.end_headers()
                self.wfile.write(raw)
            elif path == "/api/health":
                self._json(200, {"status": "UP", "backend": BACKEND, "deviceId": DEVICE_ID,
                                 "mqttPort": MQTT_PORT, "httpPort": HTTP_PORT,
                                 "alertThresholds": {"highSystolic": ALERT_HIGH_SYS, "highDiastolic": ALERT_HIGH_DIA}})
            elif path == "/api/events":
                with EVENTS_LOCK:
                    self._json(200, list(EVENTS))
            elif path == "/api/device/status":
                devices = backend_request("GET", "/api/iot/devices")["data"]
                notes = backend_request("GET", "/api/notifications?familyUserId=2")["data"][:5]
                latest = backend_request("GET", "/api/health/elder/%s/latest-blood-pressure" % ELDER_USER_ID)["data"]
                self._json(200, {"devices": devices, "familyNotifications": notes, "latestBloodPressure": latest})
            else:
                self._json(404, {"error": "not found"})
        except Exception as e:
            self._json(502, {"error": type(e).__name__, "message": str(e)})

    def do_POST(self):
        path = self.path.split("?")[0]
        try:
            body = self._body()
            if path == "/api/device/heartbeat":
                self._json(200, handle_device_heartbeat(body, "HTTP"))
            elif path == "/api/device/report":
                protocol = body.get("protocol", "HTTP")
                if protocol == "MQTT":
                    payload = {
                        "deviceId": body.get("deviceId", DEVICE_ID),
                        "elderUserId": body.get("elderUserId", ELDER_USER_ID),
                        "systolic": body["systolic"], "diastolic": body["diastolic"],
                        "heartRate": body.get("heartRate"),
                        "measuredAt": body.get("measuredAt") or generate_measured_at(),
                        "model": body.get("model", MODEL),
                    }
                    mqtt_client.publish(MQTT_HOST, MQTT_PORT,
                                        "eldercare/device/%s/blood-pressure" % DEVICE_ID, payload)
                    import time
                    time.sleep(0.3)
                    self._json(200, {"protocol": "MQTT", "mqttTopic": "eldercare/device/%s/blood-pressure" % DEVICE_ID,
                                     "published": payload,
                                     "latestBloodPressure": backend_request(
                                         "GET", "/api/health/elder/%s/latest-blood-pressure" % ELDER_USER_ID)["data"]})
                else:
                    body["measuredAt"] = body.get("measuredAt") or generate_measured_at()
                    self._json(200, handle_device_reading(body, "HTTP"))
            elif path == "/api/demo/one-click":
                self._json(200, one_click_demo(
                    int(body.get("systolic", 152)), int(body.get("diastolic", 96)),
                    body.get("heartRate", 88)))
            else:
                self._json(404, {"error": "not found"})
        except Exception as e:
            self._json(502, {"error": type(e).__name__, "message": str(e)})

    def log_message(self, fmt, *args):
        pass


def main():
    global HTTP_PORT, MQTT_PORT
    ap = argparse.ArgumentParser(description="IoT 服务端模拟器（MQTT + HTTP）")
    ap.add_argument("--http-port", type=int, default=int(os.environ.get("IOT_HTTP_PORT", "8090")))
    ap.add_argument("--mqtt-port", type=int, default=int(os.environ.get("IOT_MQTT_PORT", "1883")))
    args = ap.parse_args()
    HTTP_PORT, MQTT_PORT = args.http_port, args.mqtt_port

    threading.Thread(target=mqtt_broker_loop, args=(MQTT_HOST, MQTT_PORT), daemon=True).start()
    httpd = ThreadingHTTPServer(("0.0.0.0", HTTP_PORT), Handler)
    log_event("http", "console listening on 0.0.0.0:%s, backend=%s" % (HTTP_PORT, BACKEND))
    print("IoT simulator UP: HTTP 0.0.0.0:%s | MQTT %s:%s | backend %s" % (
        HTTP_PORT, MQTT_HOST, MQTT_PORT, BACKEND), flush=True)
    httpd.serve_forever()


if __name__ == "__main__":
    main()
