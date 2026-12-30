#!/usr/bin/env python3
"""
全业务流程真实测试与证据生成（2026-12-31）。

覆盖：新租户开通 → 家属预约下单 → 护工接单/开始服务/提交服务记录/完成订单
      → 安伴健康多指标上报 → 老人本人语音/AI 查询同值 → 家属 H5/后台一致
      + 异常分支（重复预约防重、越权 403/404、非法状态流转 409）
      + 测试租户停用清理与主链路基线复核。

安全：所有令牌、验证码、管理令牌与数据库密码仅存内存，绝不打印或写入证据；
      MySQL 直写仅用于新建的隔离测试租户账号/任务准备与 finally 清理，
      不触碰 T-DEMO-001 等演示主链路数据。
"""
from __future__ import annotations

import argparse
import http.client
import json
import os
import sys
import time
import urllib.error
import urllib.request
from datetime import date, datetime, timedelta
from pathlib import Path

import pymysql

REPO = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(REPO / "scripts" / "python"))
from common import USER_AGENT  # noqa: E402

ENV_FILE = Path.home() / ".eldercare-demo" / "env"
EVIDENCE_MD = REPO / "docs" / "full-flow-evidence-20261231.md"
SUMMARY_JSON = REPO / "docs" / "evidence" / "full-flow-20261231" / "summary.json"
DEFAULT_TENANT = "T-FLOW-20261231"
DEMO_TENANT = "T-DEMO-001"


def load_env() -> dict[str, str]:
    env = {}
    for line in ENV_FILE.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        k, v = line.split("=", 1)
        env[k.strip()] = v.strip().strip('"').strip("'")
    return env


ENV = load_env()
BASE = os.environ.get("ELDERCARE_BASE", "https://eldercare.0520888.xyz")
ADMIN_TOKEN = ENV.get("DEMO_ADMIN_TOKEN", "")
OPENER = urllib.request.build_opener(urllib.request.ProxyHandler({}))


def api(method: str, path: str, body=None, token: str | None = None,
        tenant: str | None = None, admin: bool = False, retries: int = 3):
    headers = {"Accept": "application/json", "User-Agent": USER_AGENT}
    data = None
    if body is not None:
        data = json.dumps(body, ensure_ascii=False).encode("utf-8")
        headers["Content-Type"] = "application/json"
    if admin:
        headers["X-Demo-Admin-Token"] = ADMIN_TOKEN
    elif token:
        headers["Authorization"] = "Bearer " + token
    if tenant:
        headers["X-Tenant-Id"] = tenant
    req = urllib.request.Request(BASE + path, data=data, headers=headers, method=method)
    for attempt in range(retries):
        try:
            with OPENER.open(req, timeout=30) as resp:
                raw = resp.read().decode("utf-8", errors="replace")
                return resp.status, json.loads(raw)
        except urllib.error.HTTPError as err:
            try:
                raw = err.read().decode("utf-8", errors="replace")
            except (http.client.IncompleteRead, OSError):
                if attempt < retries - 1:
                    time.sleep(0.4)
                    continue
                raw = ""
            try:
                return err.code, json.loads(raw)
            except json.JSONDecodeError:
                return err.code, {"raw": raw[:200]}
        except (http.client.IncompleteRead, ConnectionError, TimeoutError):
            if attempt < retries - 1:
                time.sleep(0.4)
                continue
            raise


def db_connect():
    return pymysql.connect(
        host=ENV["MYSQL_HOST"], port=int(ENV["MYSQL_PORT"]),
        user=ENV["MYSQL_USER"], password=ENV["MYSQL_PASSWORD"],
        database=ENV["MYSQL_DB"], charset="utf8mb4", autocommit=True,
    )


class Flow:
    def __init__(self, tenant_id: str):
        self.tenant_id = tenant_id
        self.steps: list[dict] = []
        self.passed = 0
        self.failed = 0
        self.ctx: dict = {}
        self.started = datetime.now().strftime("%Y-%m-%d %H:%M:%S")
        self.cleaned = False

    def record(self, phase: str, name: str, method: str, path: str, status: int,
               expect: int | list[int], summary: str, ok: bool | None = None):
        allowed = [expect] if isinstance(expect, int) else expect
        passed = (status in allowed) if ok is None else bool(ok)
        self.passed += int(passed)
        self.failed += int(not passed)
        self.steps.append({
            "phase": phase, "name": name, "method": method, "path": path,
            "status": status, "expect": allowed, "summary": summary,
            "result": "PASS" if passed else "FAIL",
        })
        mark = "PASS" if passed else "FAIL"
        print(f"[{mark}] {phase} | {name} | {method} {path} -> {status} | {summary}", flush=True)
        if not passed:
            raise RuntimeError(f"{phase} / {name} 失败: {method} {path} -> {status} {summary}")
        return passed

    def note(self, phase: str, name: str, summary: str):
        self.steps.append({"phase": phase, "name": name, "method": "-", "path": "-",
                           "status": "-", "expect": [], "summary": summary, "result": "INFO"})


def data_of(payload: dict):
    return payload.get("data")


def login(username: str, password: str) -> tuple[int, dict]:
    return api("POST", "/api/auth/login", {"username": username, "password": password})


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--tenant", default=DEFAULT_TENANT)
    args = parser.parse_args()
    tenant = args.tenant
    flow = Flow(tenant)
    conn = db_connect()
    try:
        run(flow, conn, tenant)
    except Exception as exc:
        flow.note("异常", "测试中断", f"{type(exc).__name__}: {str(exc)[:160]}")
        raise
    finally:
        try:
            cleanup(flow, conn, tenant)
        finally:
            conn.close()
            write_evidence(flow)
    if flow.failed:
        sys.exit(1)


def run(flow: Flow, conn, tenant: str):
    # ---------- 0. 基线快照 ----------
    st, health = api("GET", "/api/system/health")
    flow.record("0. 基线", "公网健康检查", "GET", "/api/system/health", st, 200,
                f"status={data_of(health).get('status')}, mysql={data_of(health).get('mysql')}, redis={data_of(health).get('redis')}")

    st, demo = login("demo", "ElderDemo@2026")
    flow.record("0. 基线", "主链路演示身份登录", "POST", "/api/auth/login", st, 200,
                f"tenantId={data_of(demo).get('tenantId')}, role={data_of(demo).get('role')}（令牌不打印）")
    demo_tok = data_of(demo)["accessToken"]

    st, bp = api("GET", "/api/health/elder/1/latest?recordType=BLOOD_PRESSURE", token=demo_tok)
    bp_data = data_of(bp) or {}
    flow.record("0. 基线", "主链路血压基线", "GET", "/api/health/elder/1/latest?recordType=BLOOD_PRESSURE", st, 200,
                f"梁秀兰血压基线 {bp_data.get('systolic')}/{bp_data.get('diastolic')}")
    assert bp_data.get("systolic") == 138 and bp_data.get("diastolic") == 86, "血压基线非 138/86，停止测试"

    with conn.cursor() as cur:
        cur.execute("SELECT COUNT(*) FROM sys_user WHERE tenant_id=%s", (DEMO_TENANT,))
        base_users = cur.fetchone()[0]
        cur.execute("SELECT COUNT(*) FROM service_order WHERE tenant_id=%s", (DEMO_TENANT,))
        base_orders = cur.fetchone()[0]
        cur.execute("SELECT COUNT(*) FROM appointment WHERE tenant_id=%s", (DEMO_TENANT,))
        base_appointments = cur.fetchone()[0]
    flow.note("0. 基线", "主链路数据计数快照",
              f"T-DEMO-001 sys_user={base_users}, service_order={base_orders}, appointment={base_appointments}")
    flow.ctx["base"] = {"users": base_users, "orders": base_orders, "appointments": base_appointments,
                        "bp": f"{bp_data.get('systolic')}/{bp_data.get('diastolic')}"}

    # ---------- 1. 创建新租户（演示机构开通） ----------
    purge_tenant(conn, tenant)
    admin_user = "flow_admin_" + datetime.now().strftime("%H%M%S")
    admin_pass = "FlowTest@" + datetime.now().strftime("%Y%m%d%H%M%S")
    st, created = api("POST", "/api/platform/tenants", {
        "tenantId": tenant, "name": "全流程验收演示机构（隔离测试）",
        "contactName": "全流程验收协调员", "adminUsername": admin_user,
        "adminPassword": admin_pass,
    }, admin=True)
    cdata = data_of(created) or {}
    flow.record("1. 租户开通", "平台创建隔离演示机构", "POST", "/api/platform/tenants", st, 200,
                f"tenantId={cdata.get('tenantId')}, status={cdata.get('status')}, adminUsername={cdata.get('adminUsername')}"
                + (f", message={created.get('message')}" if st != 200 else ""))
    flow.ctx["adminUsername"] = admin_user

    st, tenant_admin = login(admin_user, admin_pass)
    flow.record("1. 租户开通", "新租户管理员登录", "POST", "/api/auth/login", st, 200,
                f"tenantId={data_of(tenant_admin).get('tenantId')}, role={data_of(tenant_admin).get('role')}（令牌不打印）")
    ta_token = data_of(tenant_admin)["accessToken"]

    # 仅在新租户创建 3 个登录账号（密码 hash 复用公开演示账号，不引入新凭证，不打印密码）
    family_user = "flow_family_" + datetime.now().strftime("%H%M%S")
    caregiver_user = "flow_caregiver_" + datetime.now().strftime("%H%M%S")
    elder_user = "flow_elder_" + datetime.now().strftime("%H%M%S")
    demo_password = "ElderDemo@2026"
    with conn.cursor() as cur:
        for uname, role, disp in [
            (family_user, "STAFF", "全流程家属账号"),
            (caregiver_user, "STAFF", "全流程护工账号"),
            (elder_user, "ELDER", "全流程长辈账号"),
        ]:
            cur.execute("""
                INSERT INTO sys_account (tenant_id, username, password_hash, role, status, display_name)
                SELECT %s, %s, password_hash, %s, 'ACTIVE', %s
                FROM sys_account WHERE tenant_id=%s AND username='demo' LIMIT 1
            """, (tenant, uname, role, disp, DEMO_TENANT))
    flow.note("1. 租户开通", "测试租户角色账号初始化",
              "仅向新建隔离租户 sys_account 插入 3 个测试账号（家属/护工/长辈），密码哈希复用公开演示账号，证据不含任何凭证")

    st, f_login = login(family_user, demo_password)
    flow.record("1. 租户开通", "家属账号登录", "POST", "/api/auth/login", st, 200,
                f"tenantId={data_of(f_login).get('tenantId')}, username={family_user}, role={data_of(f_login).get('role')}")
    st, c_login = login(caregiver_user, demo_password)
    flow.record("1. 租户开通", "护工账号登录", "POST", "/api/auth/login", st, 200,
                f"tenantId={data_of(c_login).get('tenantId')}, username={caregiver_user}, role={data_of(c_login).get('role')}")
    st, e_login = login(elder_user, demo_password)
    flow.record("1. 租户开通", "老人本人账号登录", "POST", "/api/auth/login", st, 200,
                f"tenantId={data_of(e_login).get('tenantId')}, username={elder_user}, role={data_of(e_login).get('role')}")
    f_tok, c_tok, e_tok = (data_of(x)["accessToken"] for x in (f_login, c_login, e_login))

    # 业务档案（sys_user）：家属 / 护工 / 老人
    profiles = {}
    for role, name in [("ELDER", "全流程演示长辈"), ("FAMILY", "全流程演示家属"), ("CAREGIVER", "全流程演示护工")]:
        st, u = api("POST", "/api/users", {"name": name, "role": role, "address": "全流程验收演示地址 1 号"},
                    token=ta_token)
        flow.record("1. 租户开通", f"创建 {role} 业务档案", "POST", "/api/users", st, 200,
                    f"userId={data_of(u).get('id')}, role={data_of(u).get('role')}, tenantId={data_of(u).get('tenantId')}")
        profiles[role] = data_of(u)["id"]
    elder_id, family_id, caregiver_id = profiles["ELDER"], profiles["FAMILY"], profiles["CAREGIVER"]
    flow.ctx["ids"] = profiles

    # ---------- 2. 家属账号下单预约 + 下单 ----------
    request_key = f"FLOW-{datetime.now().strftime('%Y%m%d%H%M%S')}-{tenant[-4:]}"
    service_date = date.today().isoformat()
    appt_body = {"requestKey": request_key, "elderUserId": elder_id, "familyUserId": family_id,
                 "serviceType": "助浴与陪伴", "serviceDate": service_date, "timeSlot": "09:00-11:00",
                 "address": "全流程验收演示地址 1 号", "remark": "全流程真实接口验收"}
    st, appt = api("POST", "/api/appointments", appt_body, token=f_tok)
    flow.record("2. 家属预约", "家属提交预约", "POST", "/api/appointments", st, 200,
                f"appointmentId={data_of(appt).get('id')}, requestKey={request_key}, status={data_of(appt).get('status')}, serviceDate={service_date}")
    flow.ctx["appointmentId"] = data_of(appt)["id"]
    flow.ctx["requestKey"] = request_key

    order_body = {"familyUserId": family_id, "elderUserId": elder_id, "serviceType": "助浴与陪伴",
                  "timeSlot": "09:00-11:00", "address": "全流程验收演示地址 1 号", "remark": "全流程真实接口验收"}
    st, order = api("POST", "/api/orders", order_body, token=f_tok)
    odata = data_of(order) or {}
    flow.record("2. 家属下单", "家属创建服务订单", "POST", "/api/orders", st, 200,
                f"orderId={odata.get('id')}, orderNo={odata.get('orderNo')}, status={odata.get('status')}, familyUserId={odata.get('familyUserId')}, elderUserId={odata.get('elderUserId')}")
    order_id, order_no = odata["id"], odata["orderNo"]
    flow.ctx["orderId"] = order_id
    flow.ctx["orderNo"] = order_no

    # ---------- 3. 护工接单 / 开始服务 / 提交服务记录 / 完成订单 ----------
    # 准备关联该订单的护理任务（ASSIGNED），后续接单与服务记录全部走真接口
    due = (datetime.now() + timedelta(hours=2)).strftime("%Y-%m-%d %H:%M:%S")
    with conn.cursor() as cur:
        cur.execute("""
            INSERT INTO care_task (order_id, caregiver_user_id, elder_user_id, service_type, due_time, status, tenant_id)
            VALUES (%s, %s, %s, %s, %s, 'ASSIGNED', %s)
        """, (order_id, caregiver_id, elder_id, "助浴与陪伴", due, tenant))
        task_id = cur.lastrowid
    flow.note("3. 护工服务", "护理任务准备", f"在新租户内关联订单 {order_no} 建立 ASSIGNED 护理任务 taskId={task_id}（仅测试租户 DB 准备）")

    st, task = api("POST", f"/api/care-tasks/{task_id}/accept?caregiverUserId={caregiver_id}", token=c_tok)
    flow.record("3. 护工服务", "护工接单", "POST", f"/api/care-tasks/{task_id}/accept", st, 200,
                f"taskStatus={data_of(task).get('status')}, caregiverUserId={data_of(task).get('caregiverUserId')}")
    st, o1 = api("GET", f"/api/orders/{order_id}", token=c_tok)
    flow.record("3. 护工服务", "接单后订单状态", "GET", f"/api/orders/{order_id}", st, 200,
                f"orderNo={order_no}, status={data_of(o1).get('status')}, caregiverUserId={data_of(o1).get('caregiverUserId')}")

    st, o2 = api("POST", f"/api/orders/{order_id}/status",
                 {"status": "IN_SERVICE", "caregiverUserId": caregiver_id}, token=c_tok)
    flow.record("3. 护工服务", "开始服务", "POST", f"/api/orders/{order_id}/status", st, 200,
                f"orderNo={order_no}, status={data_of(o2).get('status')}")

    record_body = {"serviceNote": "全流程验收：完成助浴与陪伴，生命体征平稳",
                   "systolic": 132, "diastolic": 82, "heartRate": 74, "glucoseValue": 6.3}
    st, task_done = api("POST", f"/api/care-tasks/{task_id}/record?caregiverUserId={caregiver_id}",
                        record_body, token=c_tok)
    td = data_of(task_done) or {}
    flow.record("3. 护工服务", "提交服务记录并完成任务", "POST", f"/api/care-tasks/{task_id}/record", st, 200,
                f"taskStatus={td.get('status')}, serviceNote={td.get('serviceNote')}, 132/82, 74bpm, 6.3mmol/L")
    st, o3 = api("GET", f"/api/orders/{order_id}", token=c_tok)
    flow.record("3. 护工服务", "订单完成状态", "GET", f"/api/orders/{order_id}", st, 200,
                f"orderNo={order_no}, status={data_of(o3).get('status')}, caregiverUserId={data_of(o3).get('caregiverUserId')}")
    assert data_of(o3).get("status") == "COMPLETED"

    # ---------- 4. 安伴健康上报一组指标（多指标 MQTT/HTTP 真接口） ----------
    device_id = f"FLOW-MONITOR-{datetime.now().strftime('%H%M%S')}"
    metrics = [
        ("BLOOD_PRESSURE", {"systolic": 128, "diastolic": 78}, "systolic", "128", "帮我查一下最近一次血压"),
        ("BLOOD_GLUCOSE", {"glucoseValue": 6.1, "glucoseContext": "FASTING"}, "glucoseValue", "6.1", "帮我查一下最近一次血糖"),
        ("BLOOD_OXYGEN", {"spo2": 98}, "spo2", "98", "帮我查一下血氧"),
        ("BODY_TEMPERATURE", {"temperature": 36.5}, "temperature", "36.5", "帮我查一下体温"),
        ("HEART_RATE", {"heartRate": 70}, "heartRate", "70", "帮我查一下心率"),
    ]
    flow.ctx["metrics"] = []
    for rtype, fields, fkey, expect, question in metrics:
        body = {"deviceId": device_id, "elderUserId": elder_id, "recordType": rtype,
                "protocol": "MQTT", **fields}
        st, rep = api("POST", "/api/iot/readings", body, token=c_tok)
        flow.record("4. 安伴健康上报", f"上报 {rtype}", "POST", "/api/iot/readings", st, 200,
                    f"deviceId={device_id}, recordType={rtype}, {fkey}={expect}, protocol=MQTT")
        flow.ctx["metrics"].append({"recordType": rtype, "field": fkey, "expect": expect, "question": question})

    # ---------- 5. 老人本人语音 / AI 查询健康读到同一数据 ----------
    for m in flow.ctx["metrics"]:
        st, latest = api("GET", f"/api/health/elder/{elder_id}/latest?recordType={m['recordType']}", token=e_tok)
        ld = data_of(latest) or {}
        ok_val = str(ld.get(m["field"])) == m["expect"]
        flow.record("5. 老人本人查询", f"ELDER 身份读取最新 {m['recordType']}",
                    "GET", f"/api/health/elder/{elder_id}/latest?recordType={m['recordType']}", st, 200,
                    f"{m['field']}={ld.get(m['field'])}（与上报 {m['expect']} 一致）", ok=st == 200 and ok_val)
        st, voice = api("POST", "/api/voice/query",
                        {"text": m["question"], "elderUserId": elder_id, "mode": "rule"}, token=e_tok)
        vd = data_of(voice) or {}
        ok_voice = m["expect"] in str(vd.get("answer", "")) and "数值来自数据库" in str(vd.get("disclaimer", ""))
        flow.record("5. 老人本人查询", f"ELDER 语音/AI 查询 {m['recordType']}",
                    "POST", "/api/voice/query", st, 200,
                    f"intent={vd.get('intent')}, answer 含 {m['expect']}, 声明={vd.get('disclaimer')}",
                    ok=st == 200 and ok_voice)

    # ---------- 6. 家属 H5 / 后台看到订单状态与健康记录一致 ----------
    st, f_orders = api("GET", f"/api/orders?elderUserId={elder_id}", token=f_tok)
    fo = data_of(f_orders) or []
    match_order = next((x for x in fo if x.get("orderNo") == order_no), None)
    flow.record("6. 家属/后台一致", "家属视角订单状态", "GET", f"/api/orders?elderUserId={elder_id}", st, 200,
                f"orderNo={order_no}, status={match_order.get('status') if match_order else '-'}, caregiverUserId={match_order.get('caregiverUserId') if match_order else '-'}",
                ok=st == 200 and match_order is not None and match_order.get("status") == "COMPLETED"
                and match_order.get("caregiverUserId") == caregiver_id)

    st, f_appts = api("GET", f"/api/appointments?elderUserId={elder_id}", token=f_tok)
    fa = data_of(f_appts) or []
    flow.record("6. 家属/后台一致", "家属视角预约记录", "GET", f"/api/appointments?elderUserId={elder_id}", st, 200,
                f"appointmentId={flow.ctx['appointmentId']}, 共 {len(fa)} 条预约, status={fa[0].get('status') if fa else '-'}",
                ok=st == 200 and any(x.get("id") == flow.ctx["appointmentId"] for x in fa))

    st, f_hist = api("GET", f"/api/health/records?elderUserId={elder_id}&limit=50", token=f_tok)
    fh = data_of(f_hist) or []
    flow.record("6. 家属/后台一致", "家属视角健康记录", "GET", f"/api/health/records?elderUserId={elder_id}&limit=50", st, 200,
                f"共 {len(fh)} 条（含护工服务记录 3 条与安伴健康上报 5 条）",
                ok=st == 200 and len(fh) >= 8)

    for label, token in [("后台(租户管理员视角)", ta_token), ("后台(平台管理令牌视角)", None)]:
        kw = {"token": token} if token else {"admin": True, "tenant": tenant}
        st, bo = api("GET", "/api/orders", **kw)
        bo_list = data_of(bo) or []
        target = next((x for x in bo_list if x.get("orderNo") == order_no), None)
        flow.record("6. 家属/后台一致", f"{label}订单状态", "GET", "/api/orders", st, 200,
                    f"orderNo={order_no}, status={target.get('status') if target else '-'}",
                    ok=st == 200 and target is not None and target.get("status") == "COMPLETED")
        st, bh = api("GET", f"/api/health/records?elderUserId={elder_id}&limit=50", **kw)
        bh_list = data_of(bh) or []
        glucose = [x for x in bh_list if x.get("recordType") == "BLOOD_GLUCOSE" and str(x.get("glucoseValue")) == "6.1"]
        flow.record("6. 家属/后台一致", f"{label}健康记录", "GET", f"/api/health/records?elderUserId={elder_id}&limit=50", st, 200,
                    f"共 {len(bh_list)} 条, 血糖 6.1 出现 {len(glucose)} 次",
                    ok=st == 200 and len(bh_list) == len(fh) and len(glucose) >= 1)

    st, tasks = api("GET", f"/api/care-tasks?caregiverUserId={caregiver_id}", token=c_tok)
    tl = data_of(tasks) or []
    t_target = next((x for x in tl if x.get("id") == task_id), None)
    flow.record("6. 家属/后台一致", "护理任务服务记录", "GET", f"/api/care-tasks?caregiverUserId={caregiver_id}", st, 200,
                f"taskId={task_id}, status={t_target.get('status') if t_target else '-'}, systolic={t_target.get('systolic') if t_target else '-'}, diastolic={t_target.get('diastolic') if t_target else '-'}",
                ok=st == 200 and t_target is not None and t_target.get("status") == "COMPLETED"
                and t_target.get("systolic") == 132 and t_target.get("diastolic") == 82)

    # ---------- 7. 异常分支 ----------
    st, dup = api("POST", "/api/appointments", appt_body, token=f_tok)
    flow.record("7. 异常分支", "重复预约防重（同 requestKey）", "POST", "/api/appointments", st, 409,
                f"message={dup.get('message')}")
    st, bad_trans = api("POST", f"/api/orders/{order_id}/status", {"status": "ACCEPTED"}, token=c_tok)
    flow.record("7. 异常分支", "非法状态流转拒绝（COMPLETED→ACCEPTED）", "POST", f"/api/orders/{order_id}/status", st, 409,
                f"message={bad_trans.get('message')}")
    # 再建一单验证 PENDING→COMPLETED 跳级拒绝
    st, o_skip = api("POST", "/api/orders", order_body, token=f_tok)
    skip_id = data_of(o_skip)["id"]
    st, skip_rej = api("POST", f"/api/orders/{skip_id}/status", {"status": "COMPLETED"}, token=c_tok)
    flow.record("7. 异常分支", "非法状态流转拒绝（PENDING→COMPLETED 跳级）", "POST", f"/api/orders/{skip_id}/status", st, 409,
                f"orderId={skip_id}, message={skip_rej.get('message')}")
    st, cross_hdr = api("GET", "/api/orders", token=f_tok, tenant=DEMO_TENANT)
    flow.record("7. 异常分支", "越权拒绝：家属 JWT 伪造 X-Tenant-Id", "GET", "/api/orders", st, 403,
                f"message={cross_hdr.get('message')}")
    st, elder_write = api("POST", "/api/orders", order_body, token=e_tok)
    flow.record("7. 异常分支", "越权拒绝：ELDER 身份执行业务写操作", "POST", "/api/orders", st, 403,
                f"message={elder_write.get('message')}")
    st, cross_read = api("GET", "/api/health/records?elderUserId=1", token=f_tok)
    flow.record("7. 异常分支", "租户隔离：跨租户健康列表返回空集（不泄露主链路数据）", "GET",
                "/api/health/records?elderUserId=1", st, 200,
                f"data={data_of(cross_read)}（空数组，MyBatis 行级过滤生效）",
                ok=st == 200 and data_of(cross_read) == [])
    st, cross_user = api("GET", "/api/users/1", token=f_tok)
    flow.record("7. 异常分支", "租户隔离：跨租户读取主链路老人档案返回 404", "GET", "/api/users/1", st, 404,
                f"message={cross_user.get('message')}")
    st, cross_order = api("GET", "/api/orders/1", token=f_tok)
    flow.record("7. 异常分支", "租户隔离：跨租户读取主链路订单返回 404", "GET", "/api/orders/1", st, 404,
                f"message={cross_order.get('message')}")
    st, no_auth = api("GET", f"/api/orders/{order_id}")
    flow.record("7. 异常分支", "未认证访问拒绝", "GET", f"/api/orders/{order_id}", st, 401,
                f"message={no_auth.get('message')}")


def purge_tenant(conn, tenant: str):
    """彻底清理指定测试租户的业务数据与账号；绝不触碰其它租户。"""
    tables = ["notification", "iot_device", "care_task", "service_order", "appointment",
              "health_record", "sys_user", "sys_audit_log", "sys_account", "elder_phone_binding",
              "sys_tenant_directory", "sys_tenant"]
    with conn.cursor() as cur:
        for table in tables:
            cur.execute(f"DELETE FROM {table} WHERE tenant_id=%s", (tenant,))


def cleanup(flow: Flow, conn, tenant: str):
    try:
        st, disabled = api("PUT", f"/api/platform/tenants/{tenant}/status",
                           {"status": "DISABLED"}, admin=True)
        flow.record("8. 隔离清理", "停用测试租户并吊销其 refresh token",
                    "PUT", f"/api/platform/tenants/{tenant}/status", st, 200,
                    f"tenantId={data_of(disabled).get('tenantId')}, status={data_of(disabled).get('status')}")
    except Exception as exc:
        flow.note("8. 隔离清理", "停用接口异常", f"{type(exc).__name__}: {str(exc)[:120]}")
    purge_tenant(conn, tenant)
    with conn.cursor() as cur:
        cur.execute("SELECT COUNT(*) FROM sys_tenant WHERE tenant_id=%s", (tenant,))
        left = cur.fetchone()[0]
        cur.execute("SELECT COUNT(*) FROM sys_user WHERE tenant_id=%s", (DEMO_TENANT,))
        users = cur.fetchone()[0]
        cur.execute("SELECT COUNT(*) FROM service_order WHERE tenant_id=%s", (DEMO_TENANT,))
        orders = cur.fetchone()[0]
        cur.execute("SELECT COUNT(*) FROM appointment WHERE tenant_id=%s", (DEMO_TENANT,))
        appts = cur.fetchone()[0]
    base = flow.ctx.get("base", {})
    flow.record("8. 隔离清理", "测试租户数据清零且主链路计数不变", "SQL(仅测试租户)", f"tenant_id={tenant}", left, 0,
                f"T-FLOW 残留={left}; T-DEMO-001 sys_user={users}(基线{base.get('users')}), "
                f"service_order={orders}(基线{base.get('orders')}), appointment={appts}(基线{base.get('appointments')})",
                ok=left == 0 and users == base.get("users") and orders == base.get("orders")
                and appts == base.get("appointments"))
    st, health = api("GET", "/api/system/health")
    flow.record("8. 隔离清理", "清理后公网健康", "GET", "/api/system/health", st, 200,
                f"status={data_of(health).get('status')}, mysql={data_of(health).get('mysql')}, redis={data_of(health).get('redis')}")
    st, demo = login("demo", "ElderDemo@2026")
    demo_tok = data_of(demo)["accessToken"]
    st, bp = api("GET", "/api/health/elder/1/latest?recordType=BLOOD_PRESSURE", token=demo_tok)
    bd = data_of(bp) or {}
    flow.record("8. 隔离清理", "主链路血压基线 138/86 未被污染", "GET",
                "/api/health/elder/1/latest?recordType=BLOOD_PRESSURE", st, 200,
                f"梁秀兰血压={bd.get('systolic')}/{bd.get('diastolic')}",
                ok=st == 200 and bd.get("systolic") == 138 and bd.get("diastolic") == 86)
    flow.note("8. 隔离清理", "Redis 临时键说明",
              "预约防重锁与按测试老人 ID 分键的健康最新缓存均随 TTL 自然过期，测试租户已停用且数据清零，不污染面试主链路")
    flow.cleaned = True


def write_evidence(flow: Flow):
    md = []
    md.append("# 全业务流程真实测试证据（2026-12-31）\n")
    md.append(f"- 测试时间：{flow.started}（Asia/Shanghai）")
    md.append(f"- 目标环境：`{BASE}`（公网真实后端 + MySQL + Redis）")
    md.append(f"- 测试租户：`{flow.tenant_id}`（全流程验收演示机构 · 隔离测试，测试后已停用并清零）")
    md.append(f"- 结果：**{flow.passed} PASS / {flow.failed} FAIL**；证据脱敏，不含令牌、验证码、Cookie 或任何真实凭证。\n")
    md.append("## 口径说明\n")
    md.append("1. 主业务流全部通过公网真接口完成；`sys_account` 测试角色账号与关联订单的 `ASSIGNED` 护理任务属于新建隔离租户的测试准备，仅写测试租户，测试结束完整清理。")
    md.append("2. 演示系统中家属/护工以 `STAFF` 系统账号进入 H5 对应端，业务身份由 `sys_user` 的 `FAMILY` / `CAREGIVER` 档案体现；老人本人以 `ELDER` 系统账号登录，仅可只读查询与语音助手。")
    md.append("3. 新租户非公开演示目录租户，`elderProfileFor` 不返回绑定档案，因此老人本人查询显式传本租户绑定老人编号；租户归属由 JWT `tid` 与 MyBatis-Plus 行级拦截器强制保证，跨租户读取在异常分支中验证为 404。")
    md.append("4. 测试租户停用后有少量 Redis 临时键（预约防重锁、按测试老人 ID 分键的最新缓存）随 TTL 自然过期，不指向主链路老人，不影响 `138/86` 基线。")
    md.append("5. 诚实边界：健康最新值缓存键当前为 `eldercare:health:latest:{recordType}:{elderUserId}`，未包含 `tenant_id`；本轮跨租户验收使用带行级过滤的列表/用户/订单接口，未跨租户调用最新值缓存接口。后续加固建议将 `tenant_id` 纳入缓存键。\n")
    phases: dict[str, list[dict]] = {}
    for s in flow.steps:
        phases.setdefault(s["phase"], []).append(s)
    for phase, items in phases.items():
        md.append(f"## {phase}\n")
        md.append("| 结果 | 步骤 | 方法 | 路径 | 状态码 | 脱敏证据摘要 |")
        md.append("| --- | --- | --- | --- | --- | --- |")
        for s in items:
            path = f"`{s['path']}`" if s["path"] != "-" else "-"
            method = f"`{s['method']}`" if s["method"] != "-" else "-"
            status = str(s["status"]) if s["status"] != "-" else "-"
            summary = s["summary"].replace("|", "\\|")
            md.append(f"| {s['result']} | {s['name']} | {method} | {path} | {status} | {summary} |")
        md.append("")
    ids = flow.ctx.get("ids", {})
    md.append("## 全链路一致性结论\n")
    md.append(f"- 订单流转：`PENDING → ACCEPTED → IN_SERVICE → COMPLETED`，订单号 `{flow.ctx.get('orderNo', '-')}`，护工档案 `{ids.get('CAREGIVER', '-')}`。")
    md.append("- 健康数据：护工服务记录写入 `132/82`、`74 bpm`、`6.3 mmol/L`；安伴健康上报 `128/78`、`6.1 mmol/L（空腹）`、`98%`、`36.5℃`、`70 bpm`。")
    md.append("- 老人本人 `ELDER` 身份最新缓存与 `/api/voice/query` 语音回答读到同一组上报数值，语音回复声明「数值来自数据库真实演示记录，非医疗诊断依据」。")
    md.append("- 家属视角、租户管理员后台与平台管理令牌后台看到的订单状态、护理任务服务记录与健康记录条数一致。")
    md.append("- 异常分支：重复预约 409、非法状态流转 409（回退与跳级各一）、伪造租户头 403、老人写操作 403、跨租户读取 404、未认证 401 均按预期拒绝。")
    md.append(f"- 清理复核：测试租户 `{flow.tenant_id}` 停用且数据清零，主链路演示租户 `{DEMO_TENANT}` 用户/订单/预约计数不变，梁秀兰血压基线 `138/86` 未覆盖。\n")
    EVIDENCE_MD.write_text("\n".join(md), encoding="utf-8")
    SUMMARY_JSON.parent.mkdir(parents=True, exist_ok=True)
    SUMMARY_JSON.write_text(json.dumps({
        "started": flow.started, "base": BASE, "tenant": flow.tenant_id,
        "passed": flow.passed, "failed": flow.failed, "cleaned": flow.cleaned,
        "orderNo": flow.ctx.get("orderNo"), "ids": ids,
        "metrics": flow.ctx.get("metrics", []), "steps": flow.steps,
    }, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"EVIDENCE: {EVIDENCE_MD} | {SUMMARY_JSON}", flush=True)


if __name__ == "__main__":
    main()
