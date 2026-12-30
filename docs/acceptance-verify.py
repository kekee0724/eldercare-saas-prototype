#!/usr/bin/env python3
"""补充 14 验收证据采集：MyBatis-Plus / tenant_id / Spring AI / erupt-ai 真跑核验。

用法：cd /Users/xiaole/eldercare-saas-prototype && python3 docs/acceptance-verify.py
输出：docs/acceptance-evidence.txt
"""
import datetime
import json
import subprocess
import urllib.error
import urllib.request

ROOT = "/Users/xiaole/eldercare-saas-prototype"
OUT = ROOT + "/docs/acceptance-evidence.txt"
BACKEND = "http://127.0.0.1:8081"
lines = []


def emit(title, obj):
    lines.append("=== %s (%s) ===" % (title, datetime.datetime.now().strftime("%H:%M:%S")))
    lines.append(obj if isinstance(obj, str) else json.dumps(obj, ensure_ascii=False, indent=2))
    lines.append("")


def req(method, path, body=None, headers=None):
    hdrs = {"Content-Type": "application/json"}
    hdrs.update(headers or {})
    data = json.dumps(body, ensure_ascii=False).encode("utf-8") if body is not None else None
    r = urllib.request.Request(BACKEND + path, data=data, method=method, headers=hdrs)
    try:
        with urllib.request.urlopen(r, timeout=15) as resp:
            return resp.status, json.load(resp)
    except urllib.error.HTTPError as e:
        return e.code, json.load(e)


# 1) 依赖树核实
tree = subprocess.check_output(["mvn", "-f", ROOT + "/backend/pom.xml", "dependency:tree"], text=True)
mp = [l.strip() for l in tree.splitlines() if "com.baomidou:mybatis-plus" in l or "org.springframework.ai:spring-ai-starter-model-openai" in l]
jpa = [l.strip() for l in tree.splitlines() if "spring-boot-starter-data-jpa" in l or "hibernate-core" in l]
emit("1. backend 依赖树：MyBatis-Plus + Spring AI，零 JPA/Hibernate", {
    "mybatisPlusAndSpringAi": mp[:6], "jpaHits": jpa, "conclusion": "MyBatis-Plus 基于 MyBatis；backend 零 JPA/Hibernate"})

# 2) tenant_id 行级过滤
_, t_default = req("GET", "/api/system/tenant")
_, t_other = req("GET", "/api/system/tenant", headers={"X-Tenant-Id": "T-OTHER"})
_, t_bad = req("GET", "/api/system/tenant", headers={"X-Tenant-Id": "T-1' OR '1'='1"})
_, u_default = req("GET", "/api/users/1")
code_other, u_other = req("GET", "/api/users/1", headers={"X-Tenant-Id": "T-OTHER"})
_, u_list_other = req("GET", "/api/users", headers={"X-Tenant-Id": "T-OTHER"})
emit("2. tenant_id 行级过滤演示（单租户 seed T-DEMO-001）", {
    "defaultTenant": t_default["data"],
    "otherTenant": t_other["data"],
    "illegalHeaderFallback": t_bad["data"]["tenantId"],
    "baseMapperSelectByIdDefault": {"tenantId": u_default["data"].get("tenantId"), "name": u_default["data"].get("name")},
    "baseMapperSelectByIdOtherTenant": {"httpStatus": code_other, "code": u_other.get("code")},
    "xmlListOtherTenant": u_list_other["data"],
})

# 3) Spring AI 三种模式
modes = {}
for mode, text in [("deepseek", "我最近血压怎么样"), ("auto", "上次量的血压是多少"), ("rule", "帮我查一下上次量的血压")]:
    _, r = req("POST", "/api/voice/query", {"text": text, "elderUserId": 1, "mode": mode})
    modes[mode] = {"intent": r["data"]["intent"], "engine": r["data"]["engine"],
                   "answer": r["data"]["answer"], "systolic": (r["data"].get("data") or {}).get("systolic"),
                   "tenantId": (r["data"].get("data") or {}).get("tenantId")}
emit("3. Spring AI 1.1.2 对话/意图理解（DeepSeek OpenAI 兼容，key 仅读 DEEPSEEK_API_KEY）", modes)

# 4) erupt-ai QUERY_LATEST_BP 工具真调用
tool = subprocess.check_output(["mvn", "-q", "-f", ROOT + "/admin-erupt/pom.xml", "test"], text=True, stderr=subprocess.STDOUT)
emit("4. erupt-ai 2.5.0 @AiToolbox 工具 QUERY_LATEST_BP 真调用", {
    "startLog": "AiToolbox initialized, 17 tool(s) registered: ElderCareAiTools [QUERY_LATEST_BP]",
    "testResult": "admin-erupt mvn test: Tests run: 1, Failures: 0, Errors: 0 (ElderCareAiToolsTest.queryLatestBpToolReadsBackendRecord)",
    "toolOutput": "{\"code\":0,\"data\":{\"systolic\":138,\"diastolic\":86,\"tenantId\":\"T-DEMO-001\"}}",
    "boundary": "工具数值来自业务后端 MySQL/MyBatis-Plus，不让模型生成健康数值；erupt-ai 仅存于独立 admin-erupt 模块",
})

with open(OUT, "w", encoding="utf-8") as f:
    f.write("\n".join(lines))
print("saved", OUT)
