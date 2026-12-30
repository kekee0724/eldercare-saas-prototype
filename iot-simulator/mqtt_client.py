#!/usr/bin/env python3
"""最小 MQTT 3.1.1 客户端（仅 Python 标准库），用于 IoT 模拟器的设备上报与告警订阅验证。

支持 CONNECT / CONNACK / PUBLISH(QoS0) / SUBSCRIBE / SUBACK / PINGREQ / DISCONNECT。
仅用于本地原型演示，非生产级 MQTT 客户端（无 TLS、无 QoS2、无重连）。
"""
import argparse
import json
import socket
import struct
import time
import uuid


def encode_remaining_length(length: int) -> bytes:
    out = bytearray()
    while True:
        digit = length % 128
        length //= 128
        if length > 0:
            digit |= 0x80
        out.append(digit)
        if length == 0:
            return bytes(out)


def read_packet(sock: socket.socket):
    """从 socket 读取一个 MQTT 控制包，返回 (packet_type, flags, body)。"""
    def recv_exact(n):
        buf = bytearray()
        while len(buf) < n:
            chunk = sock.recv(n - len(buf))
            if not chunk:
                raise ConnectionError("mqtt connection closed")
            buf.extend(chunk)
        return bytes(buf)

    first = recv_exact(1)[0]
    packet_type, flags = first >> 4, first & 0x0F
    multiplier, remaining = 1, 0
    while True:
        encoded = recv_exact(1)[0]
        remaining += (encoded & 0x7F) * multiplier
        if not (encoded & 0x80):
            break
        multiplier *= 128
        if multiplier > 128 * 128 * 128:
            raise ValueError("invalid MQTT remaining length")
    return packet_type, flags, recv_exact(remaining)


def connect_packet(client_id: str, keepalive: int = 60) -> bytes:
    proto = b"MQTT"
    payload = struct.pack("!H", len(proto)) + proto + bytes([4, 0x02]) + struct.pack("!H", keepalive)
    payload += struct.pack("!H", len(client_id)) + client_id.encode("utf-8")
    return bytes([0x10]) + encode_remaining_length(len(payload)) + payload


def make_publish(topic: str, payload: bytes, qos: int = 0, packet_id: int = 0) -> bytes:
    topic_b = topic.encode("utf-8")
    variable = struct.pack("!H", len(topic_b)) + topic_b
    if qos == 1:
        variable += struct.pack("!H", packet_id)
    body = variable + payload
    return bytes([0x30 | (qos << 1)]) + encode_remaining_length(len(body)) + body


def subscribe_packet(packet_id: int, topics) -> bytes:
    variable = struct.pack("!H", packet_id)
    for topic in topics:
        tb = topic.encode("utf-8")
        variable += struct.pack("!H", len(tb)) + tb + bytes([0x00])
    return bytes([0x82]) + encode_remaining_length(len(variable)) + variable


def publish(host: str, port: int, topic: str, payload: dict | str,
            client_id: str | None = None, timeout: float = 5.0) -> bool:
    client_id = client_id or ("eldercare-sim-" + uuid.uuid4().hex[:8])
    data = payload.encode("utf-8") if isinstance(payload, str) else json.dumps(payload, ensure_ascii=False).encode("utf-8")
    with socket.create_connection((host, port), timeout=timeout) as sock:
        sock.settimeout(timeout)
        sock.sendall(connect_packet(client_id))
        ptype, _, _ = read_packet(sock)
        if ptype != 2:
            raise RuntimeError("MQTT CONNACK expected, got packet type %s" % ptype)
        sock.sendall(make_publish(topic, data, qos=0))
        sock.sendall(bytes([0xE0, 0x00]))  # DISCONNECT
    return True


def subscribe_once(host: str, port: int, topics, timeout: float = 8.0,
                   client_id: str | None = None):
    client_id = client_id or ("eldercare-watch-" + uuid.uuid4().hex[:8])
    received = []
    with socket.create_connection((host, port), timeout=timeout) as sock:
        sock.settimeout(timeout)
        sock.sendall(connect_packet(client_id))
        ptype, _, _ = read_packet(sock)
        if ptype != 2:
            raise RuntimeError("MQTT CONNACK expected")
        sock.sendall(subscribe_packet(1, topics))
        ptype, _, body = read_packet(sock)
        if ptype != 9:
            raise RuntimeError("MQTT SUBACK expected, got %s" % ptype)
        deadline = time.time() + timeout
        while time.time() < deadline:
            try:
                ptype, _, body = read_packet(sock)
            except socket.timeout:
                break
            if ptype == 3:  # PUBLISH
                tlen = struct.unpack("!H", body[:2])[0]
                topic = body[2:2 + tlen].decode("utf-8")
                payload = body[2 + tlen:].decode("utf-8", errors="replace")
                received.append({"topic": topic, "payload": payload})
            elif ptype == 12:  # PINGREQ
                sock.sendall(bytes([0xD0, 0x00]))
    return received


def main():
    ap = argparse.ArgumentParser(description="最小 MQTT 3.1.1 客户端（原型演示）")
    ap.add_argument("--mode", choices=["publish", "subscribe"], default="publish")
    ap.add_argument("--host", default="127.0.0.1")
    ap.add_argument("--port", type=int, default=1883)
    ap.add_argument("--topic", default="eldercare/device/BP-DEMO-001/heartbeat")
    ap.add_argument("--payload", default='{"deviceId":"BP-DEMO-001","elderUserId":1}')
    ap.add_argument("--timeout", type=float, default=8.0)
    args = ap.parse_args()
    if args.mode == "publish":
        publish(args.host, args.port, args.topic, args.payload)
        print("MQTT_PUBLISH_OK topic=%s" % args.topic)
    else:
        msgs = subscribe_once(args.host, args.port, [args.topic], timeout=args.timeout)
        print(json.dumps({"received": msgs}, ensure_ascii=False))


if __name__ == "__main__":
    main()
