# 5 分钟面试演示脚本（智慧养老 SaaS JD 定制原型）

> 用途：面试官要求「现场演示原型」时，按本脚本 5 分钟走完技术栈、业务闭环与诚实边界。
> 数据与截图全部为演示数据/真跑采集；公网入口 https://eldercare.0520888.xyz/ 打开即为**真实可操作界面并直连真实后端**（非静态快照），支持现场下单、语音与 IoT 上报。

## 演示前准备（30 秒）

| 项 | 本地完整演示 | 公网真实演示（推荐，免本机启动） |
| --- | --- | --- |
| 入口 | `http://127.0.0.1:5174/`（H5）、`http://127.0.0.1:8082/`（机器人模拟器）、`http://127.0.0.1:8083/`（Erupt 后台）、`http://127.0.0.1:8090/`（IoT 血压计控制面板） | https://eldercare.0520888.xyz/ （产品官网 `/`，一键进真实演示 `/app/`；另有 `/robot/`、`/admin/`、`/iot/`、`/download/`、`/api/`） |
| 基础设施 | MySQL `:3307` + Redis `:6380`（或 `docker-compose up -d`） | Mac 本机回环 `3307 / 6380`，经 Nginx `18088` + Cloudflare Tunnel 转发 |
| 后端 | `java -jar backend/target/eldercare-backend-1.0.0.jar`（`MYSQL_PORT=3307 REDIS_PORT=6380`） | 真实 Spring Boot 3.5 后端，JWT + Refresh + RBAC + tenant_id 强制过滤 |
| IoT 模拟器 | `python3 iot-simulator/server.py`（MQTT `:1883` + HTTP `:8090`） | 回环 `18090` + MQTT `18830`，经 `/iot-api/` 上报并写真实 MySQL/Redis |
| 健康检查 | `curl http://127.0.0.1:8081/api/system/ping` → `mysql: UP`、`mysqlVersion: 26.10.0`、`redis: UP`、`redisPong: PONG` | `curl https://eldercare.0520888.xyz/api/system/ping`（公开只读，无需令牌；技术细节仅 `?debug=1` 显示） |

---

## 时间轴（总计 5 分钟）

### 00:00–00:30｜开场定位（先讲清楚「为 JD 定制」）
- 话术：「这是一个**严格按智慧养老 SaaS 岗位 JD 逐条定制**的面试展示原型，不是通用后台模板。JD 11 条要求逐条对应 README 第 2 节的实现位置与演示方式；业务后端是 Java 17 + Spring Boot 3.5 + MyBatis + MySQL 8 + Redis，**零 JPA/Hibernate**；前端 uni-app 一套代码覆盖微信小程序、支付宝小程序、H5；机器人端是 Android 原生 Kotlin 工程配 Web 语音模拟器。」
- 展示：README 第 1 节 5 张真跑截图 + 第 2 节 11 条对照表。

### 00:30–01:15｜栈对齐与 Erupt 边界（回答「是不是堆框架」）
- 打开 `backend/pom.xml`：指出 `<java.version>17</java.version>`、`spring-boot-starter-parent:3.5.0`、`mybatis-spring-boot-starter:3.0.5`，无 `spring-boot-starter-data-jpa` / `hibernate-core`。
- 打开 `backend/src/main/resources/mapper/HealthRecordMapper.xml`：手写 SQL，说明没有 MyBatis-Plus 生成代码和 JPA 注解。
- 打开 `admin-erupt/pom.xml` 与 `README.md` §3「Erupt 2.5.0 与 JD 栈的关系」：
  - 坐标**先核实再使用**：`xyz.erupt:erupt-spring-boot-starter:2.5.0`（Maven Central 存在；`xyz.erupt:erupt-starter:2.5.0` 不存在）。
  - Erupt 的 UPMS 传递引入 JPA，因此**独立进程 8083** 承担管理后台 CRUD/RBAC，不污染 JD 业务栈；与 `backend/` 共享 `sys_user` 表，5 张业务表结构零改动。

### 01:15–02:00｜三角色 CRUD 与订单状态机
- `curl -s 'http://127.0.0.1:8081/api/users?role=CAREGIVER'` → 返回演示护理员列表。
- 展示 `service/OrderService.java` 的四态状态机：`PENDING → ACCEPTED → IN_SERVICE → COMPLETED`。
- 现场演示非法跃迁被拒（只读命令，不会修改数据；订单列表见 `docs/curl-evidence.txt` §3）：
  ```bash
  curl -s -w '\nHTTP %{http_code}\n' -X POST http://127.0.0.1:8081/api/orders/2/status \
    -H 'Content-Type: application/json' -d '{"status":"COMPLETED"}'
  ```
  实测响应：`{"code":409,"message":"非法状态流转: PENDING -> COMPLETED"}` + HTTP 409。
- 补充：H5 家属端订单详情有推进按钮；护理员端接单与订单联动。

### 02:00–02:45｜Redis 三处实处（不是装饰性接入）
- **最新值缓存**：`service/HealthService.java`，key `eldercare:health:latest:BLOOD_PRESSURE:1`，TTL 1800s；上报时按测量时间刷新缓存，读取优先缓存、未命中查 MySQL 回填，Redis 异常降级直查 MySQL。
  ```bash
  redis-cli -p 6380 get 'eldercare:health:latest:BLOOD_PRESSURE:1'
  ```
- **预约防重复提交**：`service/AppointmentService.java`，`SETNX + TTL 600s` + DB `request_key` 唯一索引兜底；同 `requestKey` 第二次提交返回 HTTP 409（证据 `docs/curl-evidence.txt` §9）。
- **IoT 设备心跳在线状态**：`service/IotService.java`，key `eldercare:iot:heartbeat:{deviceId}`，TTL 90s；删除该键模拟离线，`GET /api/iot/devices` 立即返回 `online=false`。

### 02:45–03:30｜IoT 一键设备上报 → 语音读到新血压（补充 12，核心亮点）
- 演示前基线：`curl -s http://127.0.0.1:8081/api/health/elder/1/latest-blood-pressure` → `138/86 mmHg`。
- 一键执行（心跳 HTTP → MQTT 上报 152/96 → 后端写 MySQL + 刷新 Redis → 语音查询 → 家属站内通知）：
  ```bash
  ./iot-simulator/one_click_demo.sh 152 96 88
  # 等价：curl -s -X POST http://127.0.0.1:8090/api/demo/one-click -H 'Content-Type: application/json' -d '{"systolic":152,"diastolic":96,"heartRate":88}'
  ```
- 预期：`voice.answer` = 「最近一次血压为 **152 比 96** 毫米汞柱，测量时间 …」；`latestBloodPressure.source` = `IOT:MQTT:BP-DEMO-001`；`familyNotificationsTop3[0].alertType` = `BLOOD_PRESSURE_HIGH`；`GET /api/notifications?familyUserId=2` 可见站内通知记录。
- 补充演示 MQTT 告警广播：订阅 `eldercare/alert/2` 后触发异常上报，可收到 `channel: in-app-notification-record-only` 的告警消息（`python3 iot-simulator/mqtt_client.py --mode subscribe --topic 'eldercare/alert/2'`）。
- **可选加分演示（补充 13 血压计控制面板）**：打开 `http://127.0.0.1:8090/` → 选「演示老人甲 / BP-DEMO-001 / MQTT」→ 点「偏高 152/96/88」预设 → 点「开始测量并上报」，展示 5 秒充气/放气倒计时动画，随后右侧实时显示告警徽章与语音播报「152 比 96」；再切换老人 #4 / `BP-DEMO-002` 与「危急 182/112/112」用「一键上报（跳过动画）」演示自定义设备经 MQTT 上报并通知家属 #5；定时自动上报开关可现场开启展示倒计时。截图见 `docs/screenshots/05-iot-panel.png`，证据见 `docs/iot-panel-evidence.txt`。
- 打开机器人模拟器（`http://127.0.0.1:8082/`）→ 点「语音助手」→ 文本兜底或语音输入 → 点击播报，对应截图 `docs/screenshots/04-voice-bp-result.png`。
- 说明可选 `mode=deepseek`（仅读本地环境变量 `DEEPSEEK_API_KEY` 做 7 类意图枚举分类，**不生成数值、不诊断**），`mode=rule` 走默认规则引擎；环境变量未配置或远端失败自动降级。

### 03:30–04:15｜适老数值与防误触
- H5 顶栏点「大字适老模式」：字号 **16px → 22px**、提高对比度、加大按钮，状态持久化（`api/elder-mode.ts`、`App.vue`）。
- IoT 血压计控制面板 `http://127.0.0.1:8090/` 使用 LCD 大数字 + 大按钮，可现场点「偏高」预设与「开始测量并上报」替代命令行。
- 机器人大字首页三入口（亲情通话 / 健康记录 / 语音助手）：
  - 亲情通话点击弹出二次确认，长按 2 秒同样触发确认，触摸抬起取消计时（`android-robot/.../MainActivity.kt`、`robot-simulator/app.js`）。
  - 明确说明：**亲情通话是入口占位，未接 RTC**，真实通话需另接声网 / 腾讯云 TRTC / WebRTC。

### 04:15–05:00｜诚实边界收尾（主动讲，别等追问）
- 逐条念 README §8 核心边界：
  1. 语音默认规则关键词匹配，**不是大模型**；DeepSeek 可选模式也仅做意图枚举分类，数值始终来自 MySQL。
  2. 亲情通话占位、未接 RTC。
  3. 生产级清单已实现 JWT + Refresh、RBAC、tenant_id 强制拦截、审计日志、日志脱敏、双层限流与演示/真实租户隔离；未实现多区域容灾、独立数据库实例、短信/APP 真实推送与生产级 MQTT Broker（详见 README §12.2）。
  4. 健康数据合规：《个人信息保护法》《数据安全法》、单独同意、加密、审计、脱敏；当前全为演示数据。
  5. Android SDK 35 已安装并真编译出 Debug APK（`docs/android-build-evidence.txt`），但未在真机运行语音识别与 TTS。
  6. 微信/支付宝小程序三端构建通过但未真机运行；H5 为完整可运行端。
  7. docker-compose 按 JD 用 `mysql:8.0`；本机 Docker daemon 未运行，真跑采用本机 MySQL 26.10.0 / Redis 8.12.0（3307/6380 隔离）。
  8. 公网入口 https://eldercare.0520888.xyz/ 打开即真实可操作界面并连真实后端（下单 / 语音 / IoT 均已公网真操作验收，见 `docs/public-live-evidence.txt`）；由 JWT、限流、CORS 白名单与演示租户定时重置保护，非静态快照，也非高可用集群。
  9. IoT 告警仅落 MySQL `notification` 表并广播到模拟主题，**未接短信/APP 推送**；MQTT Broker 为演示级最小实现（无 TLS/鉴权/集群），阈值为演示规则非医疗诊断标准。
  10. IoT 控制面板的充气倒计时为 5 秒演示动画，定时自动上报为浏览器端定时器（关页即停），非真实设备固件或袖带传感器。

---

## 面试官常见追问与应答要点

| 追问 | 应答 |
| --- | --- |
| 为什么业务后端不用 JPA？ | JD 明确要求「不要 JPA/Hibernate」，因此 Mapper XML 手写 SQL；Erupt 自带 JPA 所以拆到独立进程，保证业务侧零 JPA。 |
| Erupt 2.5.0 是怎么确认能用的？ | 先查 Maven Central 坐标（starter 真名 `erupt-spring-boot-starter:2.5.0`），再 `mvn package` 与真跑验证登录/菜单/CRUD，确认与后端共享 `sys_user` 且业务表结构零改动。 |
| Redis 和 MySQL 数据不一致怎么办？ | 最新值缓存按 `measuredAt` 比较，仅新测量不早于缓存才刷新；缓存 TTL 1800s，Redis 异常降级直查 MySQL；预约锁 TTL 600s 且有 DB 唯一索引兜底，锁过期后仍由唯一索引防重。 |
| 语音用了大模型吗？ | 默认是规则关键词原型，不包装为大模型。可选 DeepSeek 仅做 7 类意图枚举分类，数值与播报文本由本地 MySQL 记录拼装，密钥只读本地环境变量、不入库不入仓。 |
| 亲情通话能打吗？ | 不能，是防误触入口占位，生产需另接 RTC；已在 README 与页面明确标注。 |
| 多租户/权限为什么没做全？ | 作为架构预留，当前演示聚焦 JD 功能与栈对齐；Erupt UPMS 权限属于管理后台，业务 API 未做完整租户隔离与鉴权，属于明确的诚实边界。 |
| 健康数据如何合规？ | 真实上线需单独同意、传输与存储加密、审计日志、脱敏与最小必要采集；本项目全部为演示数据，未接入任何真实个人健康信息。 |
| Android APK 真编译了吗？ | 已安装 Android SDK 35 并 `./gradlew :app:assembleDebug` 真编译出 `app-debug.apk`（`docs/android-build-evidence.txt`）；但未在真实设备运行语音识别与 TTS，离线缓存用 SharedPreferences 而非 Room。 |
| IoT 告警真的推到家属手机了吗？ | 没有。仅落 MySQL `notification` 表并广播到模拟 MQTT 主题，诚实标注为站内通知记录；生产需另接短信/APP 推送网关、频次控制与用户授权。 |
| 为什么自己写 MQTT Broker 而不用 EMQX/Mosquitto？ | 为了零外部依赖、可一键启动面试演示；实现为最小 MQTT 3.1.1（CONNECT/PUBLISH/SUBSCRIBE/PINGREQ），不支持 TLS、鉴权、持久化会话和集群，生产应替换为成熟 Broker 并加设备证书与 ACL。 |
| 血压阈值 140/90 是医疗标准吗？ | 不是，只是 `application.yml` 中可配置的演示阈值，用于触发站内通知闭环，不构成医疗诊断或告警合规依据。 |
| 控制面板的充气动画和定时上报是真实设备行为吗？ | 不是。充气/放气是 5 秒前端演示动画，定时上报是浏览器端 `setInterval`（关页即停）；目的是让面试官直观操作「选老人/设备 → 调数值/预设 → 上报 → 语音播报与告警」链路，真实设备需对接固件与 MQTT 网关。 |

---

## 现场故障兜底

1. **后端连不上**：先 `curl http://127.0.0.1:8081/api/system/ping`；若 MySQL/Redis 未起，启动 `docker-compose up -d` 或本机 3307/6380 实例；前端无后端时会显示明确错误提示，不会用假数据冒充。
2. **麦克风不可用 / 浏览器不支持 Web Speech API**：模拟器提供文本输入兜底，直接输入「帮我查一下上次量的血压」。
3. **公网入口 401/429**：写接口需 H5 自动登录后携带 Bearer token；连续请求触发双层限流会返回 429，等待窗口后重试，证据见 `docs/deploy-curl-evidence.txt`。
4. **DeepSeek 不可用**：`mode=rule` 或默认 `mode=auto` 自动降级规则引擎，链路不受影响。
5. **IoT 模拟器端口冲突**：用 `python3 iot-simulator/server.py --http-port 8091 --mqtt-port 1884` 覆盖端口，并通过 `ELDERCARE_BACKEND` / `IOT_MQTT_HOST` 指向对应服务；一键脚本用 `IOT_SIM_URL` 覆盖地址。
6. **演示前想恢复基线 138/86**：重新导入 `backend/src/main/resources/db/{schema,data}.sql` 并删除 Redis 键 `eldercare:health:latest:BLOOD_PRESSURE:1`、`eldercare:health:latest:BLOOD_PRESSURE:4`、`eldercare:iot:heartbeat:BP-DEMO-001`、`eldercare:iot:heartbeat:BP-DEMO-002` 及临时 `notification` / `iot_device` 记录。

## 证据索引

- 真跑截图：`docs/screenshots/01-family-h5.png` ~ `04-voice-bp-result.png`、`05-erupt-admin.png`、`05-iot-panel.png`
- 真联调响应：`docs/curl-evidence.txt`（12 组，含重复预约 HTTP 409、Redis 缓存、Erupt CRUD 一致性、DeepSeek 可选模式）
- IoT 真联调响应：`docs/iot-evidence.txt`（11 组，含 MQTT 心跳、一键上报 152/96 → 语音读到 152/96、MQTT 告警广播、HTTP 正常上报无告警、心跳超时离线与恢复）；`docs/iot-panel-evidence.txt`（5 组，含面板配置、自定义老人 #4 / 设备 `BP-DEMO-002` 危急 182/112/112 上报 → 家属 #5 告警广播 → 语音读到 182 比 112）
- 测试：`cd backend && MYSQL_PORT=3307 REDIS_PORT=6380 mvn test` → 11/11 全绿（真 MySQL + 真 Redis）；`admin-erupt` 工具测试 1/1 通过
- 补充 14 验收证据：`docs/acceptance-evidence.txt`（MyBatis-Plus / Spring AI / erupt-ai / `tenant_id`）、`docs/android-build-evidence.txt`（Android SDK 35 真编译出 APK）
- 构建：`npm run build:h5` / `build:mp-weixin` / `build:mp-alipay` 全部通过
- 公网真操作验收（下单 / 语音 / IoT）：`docs/public-live-evidence.txt`、`docs/screenshots/11~13-public-live-*.png`；复现 `node deploy/verify-public-live.mjs`
- 详细对照与边界：`README.md` §2、§3、§7、§8、§12；`REPORT-deploy.md`
