#!/usr/bin/env python3
"""Python 辅助工具：服务端本地 whisper ASR 真转写联调 + 语音查询与数据库同值校验。

用法：
  python3 scripts/python/voice_query_check.py
  python3 scripts/python/voice_query_check.py --text '帮我查一下最近一次血糖'

诚实边界：ASR 为服务端本地 whisper.cpp 转写（音频不出机器、转写后删临时文件）；
未启用时返回 asrAvailable=false 不伪造文本。文本意图查询走真实 /api/voice/query 与数据库同值比对。
"""

import argparse
import http.client
import json
import sys
import urllib.error
import urllib.request
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from common import BASE, ELDER_USER_ID, OPENER, USER_AGENT, Checker, demo_login, request_json  # noqa: E402

# 仅用于探测上传接口骨架的最小 WAV 头（空音频，不是真实语音，不落盘）
PROBE_WAV = (
    b"RIFF\x24\x00\x00\x00WAVEfmt \x10\x00\x00\x00\x01\x00\x01\x00"
    b"\x40\x1f\x00\x00\x80\x3e\x00\x00\x02\x00\x10\x00data\x00\x00\x00\x00"
)


def probe_asr(token, audio_path=None):
    boundary = "----AnbanAsrProbe"
    head = (
        f"--{boundary}\r\n"
        'Content-Disposition: form-data; name="audio"; filename="probe.wav"\r\n'
        "Content-Type: audio/wav\r\n\r\n"
    ).encode("utf-8")
    tail = f"\r\n--{boundary}--\r\n".encode("utf-8")
    payload = Path(audio_path).read_bytes() if audio_path else PROBE_WAV
    body = head + payload + tail
    req = urllib.request.Request(
        BASE + "/api/voice/asr", data=body,
        headers={"Content-Type": f"multipart/form-data; boundary={boundary}",
                 "User-Agent": USER_AGENT,
                 "Authorization": "Bearer " + token},
        method="POST",
    )
    try:
        with OPENER.open(req, timeout=90) as resp:
            try:
                raw = resp.read()
            except http.client.IncompleteRead as err:
                raw = err.partial  # Cloudflare 分块偶发截断，partial 为完整 JSON 时可解析
            return resp.status, json.loads(raw.decode("utf-8"))
    except urllib.error.HTTPError as err:
        try:
            return err.code, json.loads(err.read().decode("utf-8"))
        except (json.JSONDecodeError, http.client.IncompleteRead, OSError):
            return err.code, {}


def main():
    parser = argparse.ArgumentParser(description="ASR 与语音查询联调校验")
    parser.add_argument("--text", default="帮我查一下最近一次血糖")
    parser.add_argument("--output", default="docs/evidence/scripts-tooling-20261231/python-voice-check.txt")
    parser.add_argument("--audio", default=None, help="真实语音 wav 文件，断言转写含血压")
    args = parser.parse_args()

    c = Checker("Python 辅助 ASR / 语音查询联调运行证据")
    token, _ = demo_login()

    asr_status, asr = probe_asr(token, args.audio)
    asr_data = (asr or {}).get("data") or {}
    if args.audio:
        c.ok(asr_status == 200 and asr_data.get("asrAvailable") is True
             and "血压" in str(asr_data.get("transcript")),
             "POST /api/voice/asr 本地 whisper 真转写中文",
             str(asr_data.get("transcript")))
    else:
        c.ok(asr_status == 200 and asr_data.get("asrAvailable") is True
             and asr_data.get("transcript") is None,
             "POST /api/voice/asr 空音频：asrAvailable=true 且不伪造识别文本",
             str(asr_data.get("message")))

    cases = [
        ("BLOOD_GLUCOSE", "glucoseValue", "LATEST_BLOOD_GLUCOSE", args.text, "血糖"),
        ("BLOOD_OXYGEN", "spo2", "LATEST_BLOOD_OXYGEN", "帮我查一下血氧", "血氧"),
    ]
    for record_type, field, intent, question, label in cases:
        st, latest = request_json(
            "GET", f"/api/health/elder/{ELDER_USER_ID}/latest?recordType={record_type}", token=token
        )
        value = ((latest or {}).get("data") or {}).get(field)
        c.ok(st == 200 and value is not None, f"GET 数据库最新 {label} 值", f"{field}={value}")
        st, voice = request_json("POST", "/api/voice/query",
                                 {"text": question, "elderUserId": ELDER_USER_ID, "mode": "rule"}, token)
        vd = (voice or {}).get("data") or {}
        c.ok(st == 200 and str(value) in str(vd.get("answer"))
             and "数值来自数据库" in str(vd.get("disclaimer")),
             f"AI 语音查 {label} 与数据库同值且声明来源", f"text={question}")
        c.ok(vd.get("intent") == intent and str(vd.get("engine")).startswith("rule"),
             f"{label} 语音意图与规则引擎识别正确",
             f"intent={vd.get('intent')} engine={vd.get('engine')}")

    st, bp = request_json(
        "GET", f"/api/health/elder/{ELDER_USER_ID}/latest?recordType=BLOOD_PRESSURE", token=token
    )
    bp_data = (bp or {}).get("data") or {}
    c.ok(st == 200 and bp_data.get("systolic") == 138 and bp_data.get("diastolic") == 86,
        "血压基线 138/86 保持不变")
    c.save(args.output)


if __name__ == "__main__":
    main()
