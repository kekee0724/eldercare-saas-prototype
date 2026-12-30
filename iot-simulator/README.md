# IoT 服务端模拟器（补充 12 + 补充 13 控制面板）

用于面试演示「血压计设备接入 → 心跳在线状态 → 异常阈值告警 → 语音查询读到新血压」闭环，并提供像真血压计一样操作的**控制面板**（`panel.html`，补充 13）。纯 Python 标准库 + 原生 HTML/CSS/JS 实现，零第三方依赖，不引入外部 MQTT Broker。

## 启动

```bash
# 1) 先启动后端 8081（需 MySQL + Redis）
cd backend && java -jar target/eldercare-backend-1.0.0.jar   # MYSQL_PORT=3307 REDIS_PORT=6380

# 2) 启动 IoT 服务端模拟器（内嵌最小 MQTT Broker 1883 + HTTP 控制台 8090）
cd iot-simulator && python3 server.py --http-port 8090 --mqtt-port 1883
```

访问控制面板：`http://127.0.0.1:8090/`。支持：

| 功能 | 操作 |
| --- | --- |
| 选老人 / 设备 / 通道 | 下拉选择演示老人（来自后端 `/api/users?role=ELDER`）、血压计（`BP-DEMO-001` / `BP-DEMO-002`）与 MQTT/HTTP 通道 |
| 调数值 | 收缩压 70–220、舒张压 40–140、心率 40–160 滑块 + 数字输入，LCD 大数字实时联动 |
| 异常值预设 | 「正常 128/82/72」「偏高 152/96/88」「危急 182/112/112」「偏低 85/55/60」一键填值 |
| 模拟测量过程 | 「开始测量并上报」播放 5 秒充气/放气倒计时动画（袖带压力条、进度条、脉搏闪烁），完成后自动上报 |
| 一键上报 | 「一键上报（跳过动画）」直接发送心跳 + 血压上报 + 语音查询；「仅发送心跳」单独验证在线状态 |
| 定时自动上报 | 开关 + 10/30/60 秒间隔，显示下次倒计时；浏览器端演示定时器，关闭页面即停止 |
| 结果闭环 | 右侧显示告警徽章、语音播报文本、设备在线状态、家属站内通知与事件流 |

面板截图：`docs/screenshots/05-iot-panel.png`；复现脚本：`node docs/capture-iot-panel.mjs`；联调证据：`docs/iot-panel-evidence.txt`。

一键脚本（等价命令）：
```bash
./iot-simulator/one_click_demo.sh
```

## 协议与 Topic 约定

| 通道 | 地址 | 说明 |
| --- | --- | --- |
| MQTT Broker | `127.0.0.1:1883`（最小 MQTT 3.1.1：CONNECT/CONNACK/PUBLISH/SUBSCRIBE/SUBACK/PINGREQ/DISCONNECT） | 设备上报与心跳接入 |
| MQTT 上报主题 | `eldercare/device/{deviceId}/blood-pressure` | JSON：`deviceId, elderUserId, systolic, diastolic, heartRate?, measuredAt?, model?` |
| MQTT 心跳主题 | `eldercare/device/{deviceId}/heartbeat` | JSON：`deviceId, elderUserId, model?` |
| MQTT 告警主题 | `eldercare/alert/{familyUserId}` | 异常阈值时由模拟器向订阅家属广播（演示级内部总线） |
| HTTP 上报 | `POST http://127.0.0.1:8090/api/device/report` | `protocol=HTTP` 或 `protocol=MQTT`（后者经真实 MQTT 发布） |
| HTTP 心跳 | `POST http://127.0.0.1:8090/api/device/heartbeat` | 转发到后端 `/api/iot/heartbeat` |
| HTTP 一键 | `POST http://127.0.0.1:8090/api/demo/one-click` | 心跳 → MQTT 上报 152/96 → 语音查询 → 通知查询 |
| 面板配置 | `GET http://127.0.0.1:8090/api/panel/config` | 老人目录、设备目录、4 组异常值预设与演示阈值 |
| 语音同源代理 | `POST http://127.0.0.1:8090/api/voice/query` | 转发到后端 `/api/voice/query`，让面板证明读到最新上报值 |
| 状态查询 | `GET http://127.0.0.1:8090/api/device/status?familyUserId=2&elderUserId=1` | 设备在线状态、家属站内通知与最近血压 |

后端接口（Spring Boot 3.5 + MyBatis，零 JPA）：
- `POST /api/iot/heartbeat`：写 Redis `eldercare:iot:heartbeat:{deviceId}`（TTL 90s）+ MySQL `iot_device` 最后心跳时间；`GET /api/iot/devices` 按 Redis 键存在性判定在线/离线。
- `POST /api/iot/readings`：复用 `HealthService` 写 `health_record` 并刷新 Redis 最新血压缓存（TTL 1800s），因此 `/api/voice/query` 立即读到新值；超演示阈值（收缩压 ≥140 或舒张压 ≥90；<90/<60 为偏低）时向同地址家属写 `notification` 站内通知记录。
- `GET /api/notifications?familyUserId=2`、`POST /api/notifications/{id}/read?familyUserId=2`：家属站内通知查询与已读标记。

独立 MQTT 客户端验证：
```bash
python3 iot-simulator/mqtt_client.py --mode publish \
  --topic eldercare/device/BP-DEMO-001/heartbeat \
  --payload '{"deviceId":"BP-DEMO-001","elderUserId":1}'
python3 iot-simulator/mqtt_client.py --mode subscribe \
  --topic 'eldercare/alert/2' --timeout 6
```

## 诚实边界

1. **站内通知记录**：异常阈值告警仅写入 MySQL `notification` 表并广播到模拟 MQTT 主题，**未接入短信、邮件、微信/APP 推送或电话外呼**，不声称已实现真实消息送达。
2. **演示级 MQTT Broker**：内嵌最小实现仅支持演示所需控制包与 QoS0/1，未实现持久化会话、TLS、鉴权、集群；生产应替换为 EMQX / Mosquitto 等 broker 并启用设备证书与 ACL。
3. **阈值非医疗标准**：140/90 与 90/60 仅为可配置演示阈值（`application.yml` 的 `app.iot.thresholds`），不构成医疗诊断或告警合规依据。
4. **设备数据为演示数据**：血压计 `BP-DEMO-001`/`BP-DEMO-002` 与测量值均为演示数据；实际设备接入需增加设备身份校验、签名与时间戳防重放。
5. **控制面板边界（补充 13）**：面板的充气/放气倒计时为 5 秒**演示动画**，不连接真实袖带压力传感器；「定时自动上报」是浏览器端 `setInterval` 演示定时器，关闭页面即停止，非设备固件定时任务；异常值预设与「危急」标签仅用于快速填值演示，不构成医疗分级或急救触发。

完整真联调证据见 `docs/iot-evidence.txt`，演示脚本见 `docs/demo-script.md`。
