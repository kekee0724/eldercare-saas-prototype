# Node / Python 辅助开发与校验工具

本目录是 JD 加分项所需的**真实可运行辅助工具**，用于公网健康、APK SHA-256、版本接口校验，以及 IoT 模拟上报、ASR/语音联调与数据一致性校验。

## 定位与边界（诚实说明）

1. **辅助工具，不冒充主系统**：主业务系统为 Spring Boot 后端、uni-app / 原生 Android 客户端与 Web 管理后台；本目录脚本仅调用主系统真实公网接口做校验与联调，不承载业务服务，不替代 `deploy/verify-final-release.mjs` 全量发布闸。
2. **去重整合**：`deploy/verify-final-release.mjs` 与 `scripts/node/*.mjs` 共用 `scripts/node/lib/check-core.mjs` 的 HTTP、SHA-256、断言与演示身份能力，没有重复实现校验逻辑；Python 工具共用 `scripts/python/common.py`。
3. **脱敏**：所有脚本输出仅含接口状态、字节数、SHA-256 与业务字段，绝不打印令牌、验证码、Cookie 或任何真实个人信息；不读取浏览器 Cookie、钥匙串、密码管理器或凭证存储。
4. **身份口径**：辅助工具使用 `/api/auth/demo-login` 设备演示身份，避免频繁重跑触发主系统 60 秒 3 次的发码限流；手机号预绑定与演示发码链路由 `deploy/verify-final-release.mjs` 全量覆盖。
5. **演示数据边界**：上报值为模拟测量演示数据，非医疗诊断；默认上报血糖与血氧，不覆盖演示血压基线 `138/86`。若显式用 `--metric BLOOD_PRESSURE` 演练血压，测后请按 `138/86` 恢复基线。

## 环境要求

- Node：18+（仅用内置 `fetch`、`node:crypto`、`node:fs`）
- Python：3.9+（仅用标准库，无第三方依赖）
- 默认目标：`https://eldercare.0520888.xyz`；可用 `ELDERCARE_BASE` 覆盖；Python 默认直连，如需系统代理设 `ELDERCARE_USE_PROXY=1`。

## Node 脚本

| 脚本路径 | 用途 | 运行命令 |
| --- | --- | --- |
| `scripts/node/lib/check-core.mjs` | 共享校验内核（与 `deploy/verify-final-release.mjs` 同源） | 由下述脚本导入 |
| `scripts/node/check-release.mjs` | 公网健康、四 App 版本接口 latest/history、四 APK 字节数与 SHA-256 三方核对 | `node scripts/node/check-release.mjs` |
| `scripts/node/iot-report.mjs` | IoT 模拟上报血氧 97% 并读回最新缓存、历史，校验血压基线未覆盖 | `node scripts/node/iot-report.mjs` |

可选网关 MQTT 桥接模式（本机运行 IoT 网关时）：

```bash
node scripts/node/iot-report.mjs --gateway http://127.0.0.1:18090
```

## Python 脚本

| 脚本路径 | 用途 | 运行命令 |
| --- | --- | --- |
| `scripts/python/common.py` | 共享接口访问、演示身份、指标范围校验与脱敏断言 | 由下述脚本导入 |
| `scripts/python/mock_health_report.py` | 血压/血糖/血氧/体温/心率 Mock 上报，范围校验、最新缓存与历史读回比对 | `python3 scripts/python/mock_health_report.py` |
| `scripts/python/voice_query_check.py` | `/api/voice/asr` 本地 whisper 真转写联调（`--audio` 传真实 wav 断言转写），`/api/voice/query` 与数据库同值校验 | `python3 scripts/python/voice_query_check.py` |

参数示例：

```bash
python3 scripts/python/mock_health_report.py --metric BLOOD_GLUCOSE --glucose 6.2 --glucose-context FASTING
python3 scripts/python/mock_health_report.py --metric BLOOD_OXYGEN --spo2 97
python3 scripts/python/mock_health_report.py --gateway http://127.0.0.1:18090 --protocol MQTT
python3 scripts/python/voice_query_check.py --text '帮我查一下最近一次血糖'
```

## 运行证据（脱敏）

证据文件在 `docs/evidence/scripts-tooling-20261231/`，官网「Node / Python 辅助开发」板块展示其摘录与截图：

- `node-check-release.txt`：16 项校验通过
- `node-iot-report.txt`、`node-iot-report-gateway.txt`：各 4 项上报与读回通过
- `python-mock-report.txt`、`python-mock-report-bp.txt`、`python-mock-report-gateway.txt`：各 4 项上报与读回通过
- `python-voice-check.txt`：8 项 ASR 骨架联调与语音/数据库同值校验通过

## 官网板块对应路径

官网新增板块链接到本仓脚本路径：

- `https://github.com/kekee0724/eldercare-saas-prototype/blob/main/scripts/node/lib/check-core.mjs`
- `https://github.com/kekee0724/eldercare-saas-prototype/blob/main/scripts/node/check-release.mjs`
- `https://github.com/kekee0724/eldercare-saas-prototype/blob/main/scripts/node/iot-report.mjs`
- `https://github.com/kekee0724/eldercare-saas-prototype/blob/main/scripts/python/common.py`
- `https://github.com/kekee0724/eldercare-saas-prototype/blob/main/scripts/python/mock_health_report.py`
- `https://github.com/kekee0724/eldercare-saas-prototype/blob/main/scripts/python/voice_query_check.py`

## 全业务流程真实测试（非辅助工具，主链路验收）

`scripts/full-flow/full_flow_check.py` 使用 Python 标准库 + `pymysql`，在公网真实后端上创建隔离测试租户并跑通「租户开通 → 家属预约下单 → 护工接单/开始服务/提交服务记录/完成订单 → 安伴健康五指标上报 → 老人本人语音与最新缓存同值 → 家属 H5/后台一致」及异常分支，测试后停用并清零测试租户：

```bash
python3 scripts/full-flow/full_flow_check.py
```

逐步真接口证据见 `docs/full-flow-evidence-20261231.md`，结构化摘要见 `docs/evidence/full-flow-20261231/summary.json`，截图见 `docs/screenshots/full-flow-20261231/`，官网「全流程证据」板块提供入口。凭据从 `~/.eldercare-demo/env` 读取，仅存内存，不打印或写入证据。
