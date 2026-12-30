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
LAST_ALERTS = {}      # deviceId -> (measuredAt, alert)，供 HTTP/MQTT 上报响应回传告警摘要

# 补充 13：控制面板可选的虚构演示老人/设备目录与异常值预设
DEVICE_CATALOG = [
    {"deviceId": "BP-DEMO-001", "elderUserId": 1, "model": "DEMO-BP-100"},
    {"deviceId": "BP-DEMO-002", "elderUserId": 4, "model": "DEMO-BP-200"},
]
PRESETS = [
    {"key": "normal", "label": "正常", "systolic": 128, "diastolic": 82, "heartRate": 72},
    {"key": "high", "label": "偏高", "systolic": 152, "diastolic": 96, "heartRate": 88},
    {"key": "critical", "label": "危急", "systolic": 182, "diastolic": 112, "heartRate": 112},
    {"key": "low", "label": "偏低", "systolic": 85, "diastolic": 55, "heartRate": 60},
]
CONSOLE_HTML = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "panel.html"),
                    encoding="utf-8").read()


def log_event(kind, detail):
    with EVENTS_LOCK:
        EVENTS.append({"time": datetime.datetime.now().strftime("%H:%M:%S"),
                       "kind": kind, "detail": detail})
        del EVENTS[:-20]


DEMO_TOKEN = {"value": ""}
DEMO_TOKEN_LOCK = threading.Lock()


def demo_token(force=False):
    with DEMO_TOKEN_LOCK:
        if DEMO_TOKEN["value"] and not force:
            return DEMO_TOKEN["value"]
        req = urllib.request.Request(BACKEND + "/api/auth/demo-login", data=b"{}", method="POST",
                                     headers={"Content-Type": "application/json"})
        with urllib.request.urlopen(req, timeout=10) as r:
            resp = json.load(r)
        DEMO_TOKEN["value"] = resp["data"]["accessToken"]
        return DEMO_TOKEN["value"]


def backend_request(method, path, body=None, timeout=10):
    data = json.dumps(body, ensure_ascii=False).encode("utf-8") if body is not None else None
    headers = {"Content-Type": "application/json", "Authorization": "Bearer " + demo_token()}
    req = urllib.request.Request(BACKEND + path, data=data, method=method, headers=headers)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            return json.load(r)
    except urllib.error.HTTPError as e:
        if e.code == 401:
            headers["Authorization"] = "Bearer " + demo_token(force=True)
            req = urllib.request.Request(BACKEND + path, data=data, method=method, headers=headers)
            with urllib.request.urlopen(req, timeout=timeout) as r:
                return json.load(r)
        raise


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
    with EVENTS_LOCK:
        LAST_ALERTS[body["deviceId"]] = (body.get("measuredAt"), alert)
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
    try:
        srv.bind((host, port))
    except OSError as exc:
        print("MQTT broker disabled (port %s:%s in use): %s" % (host, port, exc), flush=True)
        log_event("broker", "MQTT bind failed on %s:%s; HTTP console still available" % (host, port))
        return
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
            elif path == "/api/auth/demo-token":
                self._json(200, {"accessToken": demo_token()})
            elif path == "/api/health":
                self._json(200, {"status": "UP", "backend": BACKEND, "deviceId": DEVICE_ID,
                                 "mqttPort": MQTT_PORT, "httpPort": HTTP_PORT,
                                 "alertThresholds": {"highSystolic": ALERT_HIGH_SYS, "highDiastolic": ALERT_HIGH_DIA}})
            elif path == "/api/events":
                with EVENTS_LOCK:
                    self._json(200, list(EVENTS))
            elif path == "/api/panel/config":
                try:
                    elders = backend_request("GET", "/api/users?role=ELDER")["data"]
                except Exception:
                    elders = [{"id": 1, "name": "演示老人甲", "contactCode": "DEMO-E-001"},
                              {"id": 4, "name": "演示老人丁", "contactCode": "DEMO-E-002"}]
                devices = list(DEVICE_CATALOG)
                online_ids = set()
                try:
                    for d in backend_request("GET", "/api/iot/devices")["data"]:
                        online_ids.add(d["deviceId"])
                        if d["deviceId"] not in {x["deviceId"] for x in devices}:
                            devices.append({"deviceId": d["deviceId"], "elderUserId": d["elderUserId"],
                                            "model": d.get("model", MODEL)})
                except Exception:
                    pass
                self._json(200, {
                    "elders": elders, "devices": devices, "presets": PRESETS,
                    "thresholds": {"highSystolic": ALERT_HIGH_SYS, "highDiastolic": ALERT_HIGH_DIA},
                    "defaultDeviceId": DEVICE_ID, "defaultElderUserId": ELDER_USER_ID,
                    "onlineDeviceIds": sorted(online_ids),
                    "honestNote": "老人与设备目录均为虚构演示数据；充气动画与定时上报为浏览器端演示，告警仅落站内通知记录。",
                })
            elif path == "/api/device/status":
                qs = self.path.split("?", 1)[1] if "?" in self.path else ""
                params = dict(kv.split("=", 1) for kv in qs.split("&") if "=" in kv)
                family_id = params.get("familyUserId", "2")
                elder_id = params.get("elderUserId", str(ELDER_USER_ID))
                devices = backend_request("GET", "/api/iot/devices")["data"]
                notes = backend_request("GET", "/api/notifications?familyUserId=%s" % family_id)["data"][:5]
                latest = backend_request("GET", "/api/health/elder/%s/latest-blood-pressure" % elder_id)["data"]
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
                    device_id = body.get("deviceId", DEVICE_ID)
                    elder_id = body.get("elderUserId", ELDER_USER_ID)
                    payload = {
                        "deviceId": device_id,
                        "elderUserId": elder_id,
                        "systolic": body["systolic"], "diastolic": body["diastolic"],
                        "heartRate": body.get("heartRate"),
                        "measuredAt": body.get("measuredAt") or generate_measured_at(),
                        "model": body.get("model", MODEL),
                    }
                    mqtt_client.publish(MQTT_HOST, MQTT_PORT,
                                        "eldercare/device/%s/blood-pressure" % device_id, payload)
                    import time
                    time.sleep(0.3)
                    with EVENTS_LOCK:
                        measured_at, alert = LAST_ALERTS.get(device_id, (None, None))
                    if measured_at != payload["measuredAt"]:
                        alert = None
                    self._json(200, {"protocol": "MQTT", "mqttTopic": "eldercare/device/%s/blood-pressure" % device_id,
                                     "published": payload, "alert": alert,
                                     "latestBloodPressure": backend_request(
                                         "GET", "/api/health/elder/%s/latest-blood-pressure" % elder_id)["data"]})
                else:
                    body["measuredAt"] = body.get("measuredAt") or generate_measured_at()
                    self._json(200, handle_device_reading(body, "HTTP"))
            elif path == "/api/voice/query":
                # 控制面板同源调用：转发语音查血压到真实后端，证明读到最新上报值
                self._json(200, backend_request("POST", "/api/voice/query", body))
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
    ap.add_argument("--http-port", type=int, default=int(os.environ.get("IOT_HTTP_PORT", "18090")))
    ap.add_argument("--mqtt-port", type=int, default=int(os.environ.get("IOT_MQTT_PORT", "18830")))
    ap.add_argument("--bind", default=os.environ.get("IOT_BIND", "127.0.0.1"))
    args = ap.parse_args()
    HTTP_PORT, MQTT_PORT = args.http_port, args.mqtt_port

    threading.Thread(target=mqtt_broker_loop, args=(MQTT_HOST, MQTT_PORT), daemon=True).start()
    httpd = ThreadingHTTPServer((args.bind, HTTP_PORT), Handler)
    log_event("http", "console listening on %s:%s, backend=%s" % (args.bind, HTTP_PORT, BACKEND))
    print("IoT simulator UP: HTTP %s:%s | MQTT %s:%s | backend %s" % (
        args.bind, HTTP_PORT, MQTT_HOST, MQTT_PORT, BACKEND), flush=True)
    httpd.serve_forever()


if __name__ == "__main__":
    main()
