# 智慧养老 JD 原型交付报告（2026-12-30）

## 1. 双仓链接与推送核实

| 平台 | 仓库 | 可见性 | 链接 |
| --- | --- | --- | --- |
| GitHub | `kekee0724/eldercare-saas-prototype` | 公开开源 | https://github.com/kekee0724/eldercare-saas-prototype |
| Gitee | `kekeeTop/eldercare-saas-prototype` | 公开开源（所有人可见） | https://gitee.com/kekeeTop/eldercare-saas-prototype |

推送方式：本地建仓 + 多个 commit 攒批，分别 `git push -u origin main` / `git push -u gitee main`，未使用 GitHub/Gitee API 逐文件提交。补充 Erupt 2.5.0、DeepSeek 可选意图分类与公开只读演示后，均本地攒批提交并一次性推送双仓，`git ls-remote origin/gitee HEAD refs/heads/main` 核实两者一致（最终 HEAD 以仓库实际为准）。

**公开演示链接（补充 9，可直接发给面试官）**：https://eldercare-jd-demo.app.workbuddy.host/?sharecode=JLQMWU7AWT
- 只读静态快照演示（不连接后端、不接受写操作，防公开滥用），源自真跑 Spring Boot 3.5 + MySQL + Redis 导出的虚构数据；发布结果 `verified: true`，无头浏览器实测页面、快照 JSON 与 5 张截图全部加载正常。
- **部署卡点**：应用发布沙箱仅提供单端口 HTTP 服务，不支持 Java/Maven/Gradle 运行时，也不提供 MySQL/Redis；因此无法把真实业务后端直接公开，采用只读快照方案，完整可写链路按 README 第 6 节本地启动。
- **5 分钟演示脚本**：[docs/demo-script.md](docs/demo-script.md)；README 开头已明确写明「为智慧养老 SaaS 岗位 JD 逐条定制」并链接该演示与脚本。
- 注：公开只读快照采集于补充 12 之前，展示的是 138/86 基线；IoT 一键上报写操作不进入公开链接，需在本地启动 `iot-simulator/` 演示。

## 2. Commit 列表

| Hash | 说明 |
| --- | --- |
| `d4d4642` | chore: add docker-compose, MySQL 8 schema and fictional seed data |
| `18363fa` | feat(backend): Java 17 + Spring Boot 3.5 + MyBatis + MySQL + Redis REST API |
| `329ca79` | test(backend): integration tests against real MySQL and Redis |
| `8dfb302` | feat(frontend): uni-app Vue3 family/caregiver app for weixin/alipay/H5 with elder mode |
| `d0b2527` | feat(robot): Android Kotlin robot skeleton and Web speech simulator |
| `0aaf9e5` | docs: add JD mapping README, real screenshots, curl evidence and capture script |
| `f92808b` | docs: add delivery report with dual-repo links, evidence and honest boundaries |
| `7ad719b` | feat(admin): integrate verified Erupt 2.5.0 standalone admin console for CRUD and RBAC |
| `cc23686` | docs: add Erupt admin real screenshot, capture script and CRUD curl evidence |
| `914ea6c` | docs: restructure README with 11 JD items, 5 highlights, honest boundaries and Erupt relation |
| `b93b2a7` | docs: update delivery report with Erupt coordinate verification and 5 screenshots |
| `c8cb071` | feat(backend): optional DeepSeek intent classifier reading DEEPSEEK_API_KEY env only |
| `202c126` | docs: document optional DeepSeek intent mode and real curl verification |
| `38ba9d7` | docs: update delivery report with DeepSeek env injection and verification |
| `c0c0a3d` | feat(demo): add read-only public demo site with real backend snapshot |
| `8978991` | docs: add 5-minute interview demo script with commands and Q&A |
| `5ceefd8` | docs: tailor README header to JD and link public demo and demo script |
| `2c6796a` | docs: update delivery report with public demo link and deployment constraints |
| `8df143e` | docs: finalize commit hashes in delivery report |
| `67cbb20` | feat(backend): add IoT heartbeat, MQTT/HTTP readings and family in-app alert APIs |
| `d554812` | feat(iot): add zero-dependency MQTT+HTTP server simulator with one-click demo |
| `0ca3a4c` | docs: update JD IoT mapping, 5-minute demo script and add IoT evidence |
| `3f8b26b` | docs: finalize delivery report with IoT verification and commit hashes |
| `ca1f323` | feat(iot): add blood-pressure monitor control panel with animation, presets and auto-report |

## 3. 测试与真联调证据

- **后端 `mvn test`**（Java 17.0.14，真 MySQL 26.10.0 @3307 + 真 Redis 8.12.0 @6380）：
  `Tests run: 9, Failures: 0, Errors: 0, Skipped: 0, BUILD SUCCESS`
  覆盖：系统健康检查、用户三角色 CRUD、订单状态机与非法流转 409、健康上报与 Redis 最新血压缓存、预约 SETNX 防重复提交 409、护理任务接单+服务记录落库、语音意图最近血压播报文本、无环境变量时 DeepSeek 模式诚实降级、IoT 心跳/MQTT 上报/异常阈值告警/语音读到新血压闭环。
- **真 curl 联调**：`docs/curl-evidence.txt` 共 12 组真实响应；核心结果：
  - `/api/system/ping` → `mysql: UP:26.10.0`、`redis: UP:PONG`
  - `/api/health/elder/1/latest-blood-pressure` → `138/86 mmHg`（2026-12-30 08:30:00）
  - `/api/voice/query`「帮我查一下上次量的血压」→ `intent=LATEST_BLOOD_PRESSURE`，`answer=最近一次血压为 138 比 86 毫米汞柱，测量时间 2026年12月30日 08:30。`
  - 同 `requestKey` 连续提交预约 → 第一次 HTTP 200，第二次 HTTP 409（Redis 拦截）
  - Redis key `eldercare:health:latest:BLOOD_PRESSURE:1` 内容与 MySQL 一致
  - **Erupt 2.5.0 管理后台（8083）**：`/erupt-api/erupt-app` 显示 `version: 2.5.0`；`/erupt-api/login` 通过；`/erupt-api/menu` 返回 UPMS 权限菜单（含「演示档案」）；`/erupt-api/data/table/ElderCareProfileErupt` 读取同一张 `sys_user`；Erupt 新增档案后 `GET /api/users` 立即可见，Erupt 删除后同步消失；5 张业务表的列/索引/约束零改动。
  - **DeepSeek 可选意图分类（补充 8）**：密钥位置类型为尚安智能体代码库的应用 JSON 配置文件 `DeepSeek:ApiKey` 项，仅注入本地环境变量 `DEEPSEEK_API_KEY` 使用，代码只读 `System.getenv`；直连 DeepSeek API 返回 HTTP 200（`deepseek-chat` 请求返回模型 `deepseek-flash`，回复正常）。后端带该环境变量启动后：`mode=auto` 与 `mode=deepseek` 均返回 `engine=deepseek-intent-classifier`，`mode=rule` 返回 `engine=rule-keywords-prototype`，三组血压均为 MySQL 真实记录 `138/86`（`docs/curl-evidence.txt` §12）。密钥值未出现在聊天、报告、README、截图、证据文件或任何 commit 中。
- **前端三端构建**：`npm run build:h5`、`npm run build:mp-weixin`、`npm run build:mp-alipay` 均 `DONE Build complete.`
- **Erupt 模块**：`mvn package -DskipTests` 成功，启动横幅 `Spring Boot v3.5.0 Erupt Engine v2.5.0`，UPMS 自动建 `e_upms_*` 权限表。
- **Android Gradle Wrapper**：`./gradlew --version` → Gradle 8.9，Launcher JVM 17.0.14。
  `./gradlew :app:compileDebugKotlin` 失败：`SDK location not found. Define a valid SDK location with an ANDROID_HOME environment variable...`（本机未安装 Android SDK，如实记录）。
- **公开只读演示与 5 分钟脚本**：`demo-public/data/snapshot.json` 由真跑后端 11 个只读 GET + 1 个规则模式 `POST /api/voice/query` 导出（仅虚构数据）；无头浏览器本地验证标题、快照状态、订单/健康渲染、语音回放、标签切换与 5 张截图全部通过；发布后线上实测 HTTP 200、`SNAP=object`、`IMG_OK=5`。`docs/demo-script.md` 提供 0:00–5:00 分段话术、可复制命令、实测预期（含订单非法跃迁 HTTP 409）、IoT 一键演示与补充 13 控制面板操作、12 条追问应答与故障兜底。
- **IoT 服务端模拟真联调（补充 12，`docs/iot-evidence.txt` 共 11 组）**：
  - 独立 MQTT 客户端通过 `eldercare/device/BP-DEMO-001/heartbeat` 发布心跳，后端 `GET /api/iot/devices` 返回 `online=true`（Redis `eldercare:iot:heartbeat:BP-DEMO-001` TTL 90s；删除键后 `online=false`，恢复心跳后 `online=true`）。
  - `./iot-simulator/one_click_demo.sh` 一键：HTTP 心跳 → MQTT 上报 `152/96` → 后端写入 `health_record`（`source=IOT:MQTT:BP-DEMO-001`）并刷新 Redis 最新血压缓存 → `POST /api/voice/query` 播报「最近一次血压为 **152 比 96** 毫米汞柱」→ 家属 `familyUserId=2` 新增 `BLOOD_PRESSURE_HIGH` 站内通知记录。
  - MQTT 订阅 `eldercare/alert/2` 收到异常阈值广播（`channel: in-app-notification-record-only`）；HTTP 正常上报 `128/82` 返回 `alert=null`，不产生通知。
  - 证据采集后已恢复 seed 基线（138/86），IoT 临时数据清空。
- **IoT 控制面板真联调（补充 13，`docs/iot-panel-evidence.txt` 共 5 组）**：
  - `GET /api/panel/config` 从后端 `/api/users?role=ELDER` 读取 2 位演示老人（#1 演示老人甲、#4 演示老人丁），提供 2 台虚构设备（`BP-DEMO-001`/`DEMO-BP-100`、`BP-DEMO-002`/`DEMO-BP-200`）、4 组异常值预设（正常 128/82/72、偏高 152/96/88、危急 182/112/112、偏低 85/55/60）与演示阈值 140/90。
  - 选择老人 #4 + 设备 `BP-DEMO-002` + 危急预设 182/112/112 经 MQTT 上报到 `eldercare/device/BP-DEMO-002/blood-pressure`（修正了此前 MQTT 主题固定使用全局 `DEVICE_ID` 的问题），后端写入 `health_record`（`source=IOT:MQTT:BP-DEMO-002`）、刷新 Redis 最新值缓存、向 `familyUserId=5` 写 `BLOOD_PRESSURE_HIGH` 站内通知；同源代理 `POST /api/voice/query` 读到「182 比 112」；MQTT 订阅端实收 `eldercare/alert/5` 广播（`channel: in-app-notification-record-only`）；`GET /api/device/status?familyUserId=5&elderUserId=4` 返回 `online=true` 与通知记录。
  - `docs/capture-iot-panel.mjs` 无头浏览器真跑验证：预设一键填值 → 充气「袖带充气加压中…」→ 放气「放气并测量血压与脉搏…」两段倒计时动画 → 上报成功 + 告警徽章 + 语音播报「152 比 96」→ 定时开关开启显示「下次自动上报 30s」、关闭回到「未开启」；生成 `docs/screenshots/05-iot-panel.png` 后恢复 seed 基线。

## 4. 真实截图路径

无头浏览器（Chrome headless + CDP，`docs/capture.mjs`、`docs/capture-erupt.mjs`、`docs/capture-iot-panel.mjs`）在后端 + MySQL + Redis + Erupt + IoT 模拟器真跑后采集，全部演示数据虚构：

| 文件 | 内容 |
| --- | --- |
| `docs/screenshots/01-family-h5.png` | 家属端 H5：大字适老模式开启、后端状态、最近血压 138/86、服务预约/订单/健康入口 |
| `docs/screenshots/02-caregiver-h5.png` | 护理员端 H5：真实任务列表（#1 助浴护理、#2 上门测血压）、接单与提交记录按钮 |
| `docs/screenshots/03-robot-simulator.png` | 机器人 Web 模拟器首页：大字三入口、后端已连接、防误触提示 |
| `docs/screenshots/04-voice-bp-result.png` | 语音查血压结果：后端 `/api/voice/query` 返回播报文本「138 比 86 毫米汞柱，测量时间 2026年12月30日 08:30」 |
| `docs/screenshots/05-erupt-admin.png` | Erupt 2.5.0 管理后台：UPMS 权限菜单 + 演示档案 CRUD 列表（新增/编辑/删除/导出按钮） |
| `docs/screenshots/05-iot-panel.png` | IoT 血压计控制面板（补充 13）：LCD 大数字 152/96/88、袖带充气动画、滑块与正常/偏高/危急/偏低预设、定时自动上报开关、一键上报结果、告警徽章、语音播报「152 比 96」、在线状态与家属站内通知 |

前 5 张截图均已嵌入 `README.md` 最前章节并同步展示在公开只读演示页的「真跑截图」标签页；新增的 `05-iot-panel.png` 嵌入 `README.md` 截图章节与 JD 补充 13 对照行（公开只读快照采集于补充 12 之前，故不含该图）。

## 5. 隐私与合规扫描

- 项目全目录扫描（手机号、身份证号、邮箱、API Key / Bearer token 等敏感模式）：**0 命中**（新增 Erupt 模块、DeepSeek 可选能力、公开只读演示、IoT 控制面板与截图后重扫）。
- 演示数据全部虚构（演示老人甲/乙、演示小区、DEMO-* 编号），不含真实个人信息、真实联系方式或凭证。
- 补充 8 的 DeepSeek 密钥仅由尚安智能体代码库应用 JSON 配置文件定位并注入本地 shell 环境变量，代码只读环境变量；密钥值未进入聊天、报告、README、截图、curl 证据、仓库或 commit。
- 全程未读取浏览器 Cookie、钥匙串、密码管理器或任何凭证存储；凭证/验证码/二维码未经过本任务；远程空仓创建通过已登录浏览器 UI 完成，未接触会话凭证。
- `~/erupt-732*` 目录与 8080 端口上的其他任务进程未做任何改动。

## 6. 积分消耗与费率说明

- 本会话运行环境标识为 `claude-opus-6`，并非派活包预设的 Hy4.1 flash；当前工具集未提供积分余额/费率查询接口，且按约束禁止读取本地凭证存储，因此**无法核实该账户的费率与真实积分消耗**。
- 本任务未调用任何额外付费/消耗积分的生成能力（未使用视频生成、图片生成、付费订阅），未绑卡、未开通付费订阅，未触及「接近 90 停下」的消费阈值。
- 若后续需要按派活包口径核算，请在具备账户查询入口的环境中核对实际消耗。

## 7. 遗留问题与边界（与 README §8 一致）

1. **Android APK 编译未验证**：缺 Android SDK 35（见 §3 报错）；源码、Manifest、布局、Gradle Wrapper 完整，需在装 SDK 的环境执行 `./gradlew :app:assembleDebug`。
2. **小程序真机未运行**：三端构建均通过，但微信/支付宝小程序未在开发者工具真机运行（需替换 `mp-weixin.appid` 占位并配置合法域名）；H5 为完整可运行演示端。
3. **MySQL 版本差异**：`docker-compose.yml` 按 JD 使用 `mysql:8.0`；本机 Docker daemon 未运行，真跑验证使用 Homebrew MySQL `26.10.0`（兼容 MySQL 8 协议与 SQL）+ Redis `8.12.0`，端口 3307/6380 隔离。
4. **公开演示链接与部署卡点**：已发布只读静态快照演示（见 §1），沙箱不支持 Java/Maven/Gradle 与 MySQL/Redis，故公开链接不连真实后端、不接受写操作；完整可写链路按 README 第 6 节本地启动。
5. **语音意图不是大模型**：`/api/voice/query` 默认引擎为规则+关键词匹配（`engine: rule-keywords-prototype`），不包装为 LLM/NLP 能力；注入本地环境变量 `DEEPSEEK_API_KEY` 后可选启用 DeepSeek 仅做 7 类意图枚举分类（`engine: deepseek-intent-classifier`），数值与播报文本始终来自本地 MySQL/MyBatis 真实记录，不让大模型生成健康数值或诊断结论，未配置环境变量时自动降级规则引擎。
6. **亲情通话占位与 RTC**：Android 与模拟器亲情通话仅为防误触入口占位，未接真实通话；真实通话需另接 RTC（声网/腾讯云 TRTC/WebRTC）与信令、号码隐私保护。
7. **多租户与角色隔离预留**：演示库为单租户，业务 REST 尚未做 `tenant_id` 数据隔离与服务端 RBAC 鉴权；Erupt UPMS 的权限属于管理后台，不等同于业务侧多租户隔离。
8. **合规主动提示**：健康数据属敏感个人信息，正式上线需遵循《个人信息保护法》《数据安全法》及健康管理服务规范（单独同意、加密、审计、脱敏、保留期限）；本项目全虚构数据，不构成医疗诊断依据。
9. **Erupt 演示配置**：本地关闭传输加密与遥测以便验收，生产须恢复安全配置并修改官方默认演示账号密码；Erupt 的 JPA 仅存在于独立模块 `admin-erupt/`，业务后端 `backend/` 保持零 JPA/Hibernate。
10. **IoT 服务端模拟边界（补充 12）**：异常阈值告警仅落 MySQL `notification` 表并广播到模拟 MQTT 主题，未接短信/邮件/APP 推送或电话外呼；`iot-simulator` 为演示级最小 MQTT 3.1.1 Broker（无 TLS、鉴权、持久化会话与集群），生产应替换为 EMQX/Mosquitto 并启用设备证书与 ACL；140/90 与 90/60 为可配置演示阈值，非医疗诊断标准；设备与数值全虚构。
11. **IoT 控制面板边界（补充 13）**：充气/放气倒计时为 5 秒前端演示动画，不连接真实袖带传感器；定时自动上报为浏览器端 `setInterval` 演示定时器，关闭页面即停止，非设备固件定时任务；异常值预设与「危急」标签仅用于快速填充演示数值，不构成医疗分级或急救触发。
