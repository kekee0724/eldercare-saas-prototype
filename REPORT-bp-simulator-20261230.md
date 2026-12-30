# 模拟血压计安卓 App 验收报告（2026-12-30）

## 1. 结论与执行顺序

按排队要求，先核对前序「安伴换名/图标 + Android 语音修复 + 定版发布」已全部完成并收尾：`4beae9d` 已同步 GitHub `origin/main` 与 Gitee `gitee/main`；随后启动本项。

本项交付**独立 Android 工程** `android-bp-simulator/`（包名 `com.eldercare.bpsimulator`，`1.0.0` / versionCode 1），复用现有公网真实接口实现「模拟测量 → 真实上报 → 家属站内通知 → 语音播报 / AI 语音查血压」闭环。**未改动** `android-robot/`、安伴 `2.0.1` APK、下载页、Nginx/launchd/CF Tunnel 或后端代码，公网演示环境未受影响。

## 2. 红线遵守与积分说明

| 项目 | 执行情况 |
|---|---|
| 模型与费率 | 保持 `Hy4.1 flash new 0.03x`，未切换更高费率、未自行加码、未绑卡、未发起额外付费生成 |
| 频控 / 上限 | 本项执行期间未触发 429 频控或额度上限提示；如后续出现将立即停下在对话中报告 |
| 本会话界面显示的已消耗积分 | **工具侧无法读取会话界面显示的积分数值**，不作臆测，请小乐在界面核对；小乐已批准今日额外 +100 积分 |
| 凭证边界 | 未读取浏览器 Cookie、钥匙串、密码管理器或任何凭证存储；App 演示令牌仅存内存，不落盘、不读取本机凭证 |
| 未跟踪文件 | `git status` 核对仅有两个既有未跟踪 `.miora` 文件，未提交、未删除、未修改 |
| 提交方式 | 本地 `commit` 后批量 `push origin main` 与 `push gitee main`，不逐文件 API 提交 |

## 3. 工程与功能

| 文件 | 作用 |
|---|---|
| `android-bp-simulator/app/build.gradle.kts` | Gradle 8.7.3 / Kotlin 2.0.21 / Compose BOM 2024.12.01，依赖版本与 `android-robot` 对齐 |
| `.../logic/BpSimulatorLogic.kt` | 纯 JVM 逻辑：老人/设备/预设目录、与后端一致的演示阈值（≥140/90 偏高、≥180/110 危急、<90/60 偏低）、参数校验、5 秒测量状态机、朗读文本、老人可读错误文案 |
| `.../data/BpApi.kt`、`.../data/BpRepository.kt` | Retrofit/OkHttp 接口与内存会话；`POST /api/auth/demo-login`、`POST /api/iot/readings`、`POST /api/voice/query`、`GET /api/health/elder/{id}/latest-blood-pressure`；401 自动刷新会话一次；超时 10/15 秒 |
| `.../ui/BpViewModel.kt` | 测量进度（50 步 × 100 ms）、取消、预设与滑块、上报、语音查询；异常统一映射为老人可读文案 |
| `.../ui/BpSimulatorScreen.kt`、`.../ui/Theme.kt`、`.../MainActivity.kt` | 适老大字 LCD、袖带充气/放气圆环动画、倒计时、结果卡、AI 回答卡（含「AI 生成说明」）、语音合成开关与医疗边界声明 |
| `.../res/mipmap-*/ic_launcher.png`、`drawable-nodpi/anban_brand_mark.png` | **预览版图标（待确认，未定版）**：沿用安伴字形风格 `docs/design/anban-icon-512.png` 生成各密度图标，当前工程为方案 B 预览实现 |
| `android-bp-simulator/README.md` | 构建、测试与演示边界说明 |

界面数据来源 `IOT:HTTP:...` / `IOT:MQTT:...` 在 UI 统一显示为「血压计」，不暴露 IP、端口、状态码、异常堆栈或技术栈。

## 4. 本地验证证据

- 命令：`export ANDROID_HOME=/Users/xiaole/eldercare-saas-prototype/.runtime/android-sdk && ./gradlew testDebugUnitTest assembleDebug`
- 结果：`BUILD SUCCESSFUL in 1m 36s`，41 个任务执行完成。
- 单元测试：`TEST-com.eldercare.bpsimulator.BpSimulatorLogicTest.xml` → `tests="7" skipped="0" failures="0" errors="0"`；覆盖 4 组预设分级、阈值边界、参数范围校验、测量状态机、朗读文本医疗边界、错误文案脱敏、老人/设备目录联动。
- Debug APK：`app/build/outputs/apk/debug/app-debug.apk`
  - 包名 `com.eldercare.bpsimulator`，`versionCode=1`，`versionName=1.0.0`，`minSdk=26`，`targetSdk=35`
  - 大小 `17,356,732` 字节（约 16.55 MB）
  - SHA-256 `8036c9824c04305ff7307b69b69a11dbfe1fd5c26a54dbd2b7c89f178041a915`
  - 权限仅 `INTERNET`、`ACCESS_NETWORK_STATE`（及系统动态接收器权限），无麦克风/定位/存储权限

## 5. 公网只读复测（未写入演示库）

| 路径 | 结果 |
|---|---|
| `/`、`/app/`、`/robot/`、`/download/`、`/iot/`、`/api/system/health` | 全部 200 |
| `/api/iot/devices`、`/api/health/elder/1/latest-blood-pressure` | 无令牌 401（预期）；带 `demo-login` 的 Bearer + `X-Tenant-Id` 后均 200 |
| `POST /api/voice/query`「帮我查一下上次量的血压」 | 200，`intent=LATEST_BLOOD_PRESSURE`，answer「最近一次血压为 138 比 86 毫米汞柱，测量时间 2026年12月30日 08:30。」 |

为保持明天面试演示库的当前最新血压值不变，本轮**未执行** `POST /api/iot/readings` 写操作；上报链路在既有 IoT 面板（`docs/iot-panel-evidence.txt`）已验证，App 使用同一接口与字段契约。

## 6. 诚实边界与回滚

1. **真机实测待小乐完成**：本轮为单元测试 + Debug APK 构建验证，未在真机运行测量动画、TTS 播报与真实上报；真机首次上报会覆盖演示库中该老人的最新血压缓存，建议面试前按脚本演示一遍并确认目标老人/数值。
2. **「模拟 MQTT」非真实 MQTT 连接**：仅为后端 `source` 标记（`IOT:MQTT:...`），实际均经公网 HTTP 接口完成；界面已明示。
3. **医疗边界**：老人、设备与数值全虚构；充气动画为手机端模拟；异常仅落家属站内通知记录，非真实推送，非医疗诊断依据。
4. **未纳入下载页**：为避免覆盖定版安伴 `2.0.1` APK 与下载页，本 App 仅提供本地 Debug APK；如需上线下载页或改成正式签名包，请小乐明确批准后再执行。
5. **新 App 图标待确认（未定版）**：当前工程仅使用沿用安伴字形风格的预览版图标；已出 A/B/C 三方案预览交小乐过目，确认前不宣称定版、不替换安伴 2.0.1 下载页图标与官网 favicon，详见第 9 节。
6. **回滚**：本项零部署改动；回滚只需删除 `android-bp-simulator/`、本报告与 README 第 17 节并提交 revert，现有公网服务不中断。

## 7. 下一步建议

- 小乐在真机安装 `app-debug.apk`，依次演示「正常 128/82/72」与「偏高 152/96/88」两组，核对上报结果、家属站内通知与语音播报。
- 若确认现场需要独立下载入口，再批准打包正式签名版并更新下载页与 Nginx 配置。

## 8. 补齐功能硬验收（2026-12-30 22:21）

按追加排队要求，在定版发布之后执行补齐验收。开始前 `git status` 核对基线为 `61ed295`，工作区仅两个既有未跟踪 `.miora` 文件，全程未提交、未删除、未修改。

- **可执行验收脚本**：`deploy/verify-bp-simulator.mjs`；**脱敏证据**：`docs/bp-simulator-acceptance-evidence.txt`（时间 `2026-12-30T14:21:16.586Z`，**30/30 PASS**，不记录令牌）。
- **静态功能断言（8 项）**：4 组预设数值、阈值分级（140/90、180/110、90/60）、5 秒 50 步测量状态机与取消入口、公网统一入口与 `/api/iot/readings`、`/api/voice/query`、`/api/auth/demo-login` 契约、AI 回答与「AI 生成说明」显式标注、数据来源「血压计」与错误脱敏、权限最小化、演示会话仅存内存。
- **公网入口与鉴权（9 项）**：`/`、`/app/`、`/robot/`、`/download/`、`/iot/`、`/api/system/health` 全 200；demo-login 200 且零地址/端口/令牌泄漏；无令牌访问健康接口 401；设备列表与 #1 基线 `138/86` 核对。
- **负例与真实写链路闭环（13 项）**：收缩压 ≤ 舒张压被拒 400；仅对演示老人 `#4` / `BP-DEMO-002` 上报 `152/96/88`（`source=IOT:HTTP:BP-DEMO-002`）→ MySQL 写入与最新值缓存刷新 → `BLOOD_PRESSURE_HIGH` 告警与家属 #5 站内通知 1 条 → `/api/health/elder/4/latest-blood-pressure` 读到 152/96 → `/api/voice/query` 读到「152 比 96」且带「AI 生成说明」→ `/api/notifications?familyUserId=5` 命中告警 → `BP-DEMO-002` 心跳在线；**面试主链路 #1 最新血压仍为 138/86，未被改动**。
- **界面预览渲染截图（标注「渲染」，非模拟器实拍）**：可编辑预览稿 `docs/bp-simulator-preview.html`（由 `deploy/capture-bp-simulator-preview.mjs` 按 Compose/Material3 视觉令牌生成，只读真实接口数据）；`docs/screenshots/bp-simulator/01-main-lcd.png`（主界面 LCD / 预设 / 老人设备选择）、`02-result-ai.png`（上报结果 / AI 回答与 AI 生成说明），同步镜像 `~/workspace/eldercare/screenshots/bp-simulator/`。
- **本地复验**：`./gradlew testDebugUnitTest assembleDebug` 保持绿（7/7 单测，APK SHA-256 与第 4 节一致）。
- **红线与积分**：保持 `Hy4.1 flash new 0.03x`，未切更高费率、未加码、未绑卡、未触发 429 频控；**本会话界面显示的已消耗积分工具侧无法读取，不作臆测，请小乐在界面核对**。未读取 Cookie、钥匙串、密码管理器或任何凭证存储。
- **验收边界**：脚本覆盖源码契约、公网接口与真实写链路闭环；真机动画、TTS 播报与真机交互仍待小乐按第 7 节实测。

## 9. 新 App 图标预览（待小乐确认，未定版）

按第 1) 条要求，图标沿用安伴字形风格（青绿底 + 白色「安伴」竖排字形 + 金色小圆点）先出预览图交小乐过目，**不擅自定版**。

| 方案 | 说明 | 状态 |
|---|---|---|
| A · 字形 + 血压计识别条（推荐） | 安伴字形原标，底部加深青识别条「模拟血压计」，与安伴机器人 App 同族但一眼区分用途 | 待确认 |
| B · 安伴字形原标 | 直接沿用安伴字形图标，仅靠应用名「安伴模拟血压计」区分；当前工程 mipmap 采用此预览实现 | 待确认（当前预览实现） |
| C · 字形 + 血压徽章 | 安伴字形 + 右下角血压波形金色徽章，强调监测属性，小尺寸细节略密集 | 待确认 |

- **可编辑预览稿**：`docs/bp-simulator-icon-preview.html`；**渲染截图**：`docs/screenshots/bp-simulator/03-icon-preview.png`（标注「渲染 · 预览待确认」，非真机实拍）；生成脚本 `deploy/render-bp-simulator-icon-preview.mjs`；已同步镜像 `~/workspace/eldercare/screenshots/bp-simulator/`。
- **第 1) 条逐项核对**：独立工程 `android-bp-simulator/`（最稳妥，不触碰 `android-robot/`）；包名 `com.eldercare.bpsimulator` 与安伴机器人 App `com.eldercare.robot` 区分；应用名「安伴模拟血压计」体现模拟血压计；Kotlin + Jetpack Compose + Material3，与现有安卓一致；适老大字（LCD 62sp、主按钮 19sp、正文 15–17sp）；图标沿用安伴风格字形，预览待确认。
- **确认前边界**：不宣称定版、不改安伴 2.0.1 下载页图标与官网 favicon；待小乐选定方案或给出修改方向后再重生成 mipmap 并复验构建。

## 10. 第 2) 条界面逐项核对（2026-12-30 22:30）

按第 2) 条逐项补齐并复验；第 1) 条图标「待确认、未定版」口径不变。开始前 `git status` 核对基线 `a4a83f0`，两个既有未跟踪 `.miora` 文件未提交、未删除、未修改。

| 要求 | 实现与验证 | 状态 |
|---|---|---|
| 收缩压 / 舒张压 / 心率：滑块 + 步进 + 数字显示，范围 60–260 / 40–160 / 40–180 且收缩>舒张，非法诚实提示 | `StepperSliderRow` 提供滑块、`−`/`+` 步进（±2）与可手输数字框；`BpSimulatorLogic.validateReading` 按精确范围与收缩>舒张校验，界面实时显示红底提示并禁用上报按钮；空输入/越界/倒挂均给老人可读文案，不暴露技术细节 | 通过 |
| 选老人 / 设备：从公网真实接口拉演示目录，拉不到时内置演示目录兜底并标注 | `GET /api/users`（过滤 `role=ELDER`）+ `GET /api/iot/devices` 拉取；启动时自动加载，支持「刷新目录」；失败或空返回内置目录并显式标注「内置演示目录兜底（未连上公网目录）」，成功标注「公网目录」；当前公网目录实测 3 位 ELDER（梁秀兰、郑瑞昌、邱国安）与 1 台血压计 `BP-DEMO-002` | 通过 |
| 异常预设（正常 / 偏高 / 危急 / 偏低一键填） | 4 组预设 `128/82/72`、`152/96/88`、`182/112/112`、`85/55/60` 一键填入，全部在新范围内并通过校验 | 通过 |
| 充气倒计时动画：充气加压 → 放气测量两段，可取消，防重复点击 | 第一段充气加压 3 秒、第二段放气测量 2 秒，共 5 秒 50 步；圆环 + 两段进度条 + 阶段标签 + 总倒计时；测量中显示「取消」按钮，`busy` 状态拦截重复点击与切换老人/设备/数值 | 通过 |
| 一键上报 | 主按钮「一键测量并上报」，测量完成调用真实 `POST /api/iot/readings`，展示上报数值、告警标题与家属站内通知记录数 | 通过 |
| 定时自动上报可选（有则开关明确） | 新增「定时自动上报（可选）」卡片，Switch **默认关闭**；可选 1 / 5 / 15 分钟间隔，显示下次自动测量倒计时与已自动上报次数；测量中跳过本轮，关闭开关立即停止，非法数值不允许开启 | 通过 |

- **本地测试与构建**：`./gradlew testDebugUnitTest assembleDebug` 通过，单元测试 **9/9**（新增精确范围、步进/空输入、两段时长与阶段百分比、目录来源、自动上报间隔断言）；当前 Debug APK `17,381,745` 字节，SHA-256 `eb42ec5bbe89a4012224916377bbbdf8673cd35b99316dac10ecbd5c2bccdcf2`（覆盖第 4 节首轮 APK 哈希）。
- **功能硬验收**：`deploy/verify-bp-simulator.mjs` 执行 **36/36 PASS**，脱敏证据 `docs/bp-simulator-acceptance-evidence.txt`（`2026-12-30T14:30:22.451Z`，不记录令牌）。新增 4 项源码断言与 2 项公网目录断言；写链路仍仅老人 `#4` / `BP-DEMO-002` 上报 `152/96/88`，面试主链路 `#1` 最新血压保持 `138/86`。
- **界面预览更新**：可编辑稿 `docs/bp-simulator-preview.html` 与 `docs/screenshots/bp-simulator/01-main-lcd.png`、`02-result-ai.png` 已按新界面重渲染（真实公网目录与血压数据，标注「渲染 · 非模拟器实拍 · 图标待确认」），同步截图镜像目录。
- **红线与积分**：保持 `Hy4.1 flash new 0.03x`，未切更高费率、未加码、未绑卡、未触发 429 频控；**本会话界面显示的已消耗积分工具侧无法读取，不作臆测，请小乐在界面核对**。未读取 Cookie、钥匙串、密码管理器或任何凭证存储；公网部署零改动。
- **诚实边界**：真机测量动画、TTS 播报、手输越界交互与定时自动上报仍需小乐在真机实测；定时自动上报会持续写入演示库，演示结束后请及时关闭。

## 11. 第 3) 条上报真实交互（2026-12-30 22:37）

按第 3) 条把上报从单一 HTTP 直连升级为「先心跳、再上报」的双模式真实链路；默认公网 `https://eldercare.0520888.xyz`，默认模式为 MQTT（网关）。开始前 `git status` 核对基线 `500361a`，两个既有未跟踪 `.miora` 文件未提交、未删除、未修改。

| 要求 | 实现与公网证据 | 状态 |
|---|---|---|
| 默认公网，先心跳再上报，走 `/iot-api/device/heartbeat` 与 `/iot-api/device/report`（服务端 MQTT 入库） | MQTT 模式先 `POST /iot-api/device/heartbeat`（`online=true`），再 `POST /iot-api/device/report`（`protocol=MQTT`）；服务端发布 `eldercare/device/BP-DEMO-002/blood-pressure`，订阅端入库 `source=IOT:MQTT:BP-DEMO-002` 并触发 `BLOOD_PRESSURE_HIGH` 站内通知 | 通过 |
| MQTT / HTTP 模式选择与诚实说明，不假装手机直连 MQTT TCP | 界面提供 `MQTT（默认·网关）` / `HTTP（直连）`；说明公网 MQTT Broker 只绑回环、手机不直连 MQTT TCP、由服务端发布主题入库；后端已有直连 HTTP 接口 `/api/iot/heartbeat` + `/api/iot/readings`，HTTP 模式走之，两者最终写入同一演示库，差异仅在是否经服务端 MQTT 主题 | 通过 |
| 上报成功回读：最新血压与语音查询读到刚上报值 | `BpRepository.verifyReadback` 在成功后回读 `/api/health/elder/{id}/latest-blood-pressure` 与 `/api/voice/query` 并比对数值；界面显示「回读一致：最新血压 152/96，语音查询读到『152 比 96』」；不一致时诚实提示稍后确认，不误报成功 | 通过 |
| 界面显示上报结果、告警状态、医疗边界 | 结果卡展示上报数值、投递路径与记录标记；命中家属通知时显示「已通知家属（演示）：家属站内通知记录 N 条，仅站内记录，非真实推送」；未命中显示未触发说明；底部与 AI 回答均保留「演示数据全虚构，非医疗诊断依据」 | 通过 |
| 失败保留填写、可重试、老人能懂不露技术细节 | 失败仅清进度与旧结果，保留老人/设备/模式/三项数值；错误卡提供「重试上报」按钮，重走心跳 + 上报；`friendlyError` 对超时、断网、5xx 与空响应统一映射为老人可读文案，不暴露地址、端口、状态码或堆栈 | 通过 |

- **两条真实链路均在公网跑通**（老人 `#4` / `BP-DEMO-002` / `152/96/88`）：
  - MQTT 网关：`/iot-api/device/heartbeat` 200 → `/iot-api/device/report` 200（`mqttTopic=eldercare/device/BP-DEMO-002/blood-pressure`、`source=IOT:MQTT:BP-DEMO-002`、`alert=BLOOD_PRESSURE_HIGH`、通知 1 条）→ 最新血压与语音查询均回读到 152/96。
  - HTTP 直连：`/api/iot/heartbeat` 200 → `/api/iot/readings` 200（`source=IOT:HTTP:BP-DEMO-002`）→ 最新血压与语音查询均回读到 152/96。
  - **面试主链路 `#1` 最新血压保持 `138/86`，未被改动**。
- **本地测试与构建**：`./gradlew testDebugUnitTest assembleDebug` 通过，单元测试 **11/11**（新增默认模式、诚实路径说明、5xx 友好提示断言）；APK `17,399,836` 字节，SHA-256 `e152d4ba449158b33882aeac47ea477e3a077f8c3f3b6ffda323ace7a81de172`（覆盖第 10 节首轮哈希）。
- **功能硬验收**：`deploy/verify-bp-simulator.mjs` 执行 **47/47 PASS**，脱敏证据 `docs/bp-simulator-acceptance-evidence.txt`（`2026-12-30T14:36:45.462Z`，不记录令牌）。
- **界面预览更新**：`docs/screenshots/bp-simulator/01-main-lcd.png`、`02-result-ai.png` 与可编辑稿 `docs/bp-simulator-preview.html` 已按第 3) 条重渲染，结果屏数据来自真实 MQTT 网关上报与回读，标注「渲染 · 非模拟器实拍 · 图标待确认」。
- **红线与积分**：保持 `Hy4.1 flash new 0.03x`，未切更高费率、未加码、未绑卡、未触发 429 频控；**本会话界面显示的已消耗积分工具侧无法读取，不作臆测，请小乐在界面核对**。未读取 Cookie、钥匙串、密码管理器或任何凭证存储；公网部署零改动。
- **诚实边界**：手机仅通过公网 HTTPS 调用网关接口，从未建立 MQTT TCP 连接；真机失败重试、回读展示与双模式切换仍需小乐按第 7 节实测；图标仍待确认、未定版。

## 12. 第 4) 条下载页独立卡与官网入口（2026-12-30 22:47）

按第 4) 条在 `https://eldercare.0520888.xyz/download/` 新增**模拟血压计独立 APK 下载卡**，官网 `#demo` 演示入口同步加链接；安伴机器人 App 的 APK 与图标**本轮未替换发布**。开始前 `git status` 核对基线 `8447e0a`，两个既有未跟踪 `.miora` 文件未提交、未删除、未修改。

| 要求 | 实现与公网证据 | 状态 |
|---|---|---|
| `/download/` 新增模拟血压计 APK 下载卡（版本/大小/SHA-256/安装说明/与安伴机器人 App 关系说明） | 新增 `<section id="bp-simulator">` 独立卡，标注 `1.0.0 (versionCode 1)`、`16.59 MB（17,399,836 字节）`、`com.eldercare.bpsimulator`、SHA-256 `e152d4ba449158b33882aeac47ea477e3a077f8c3f3b6ffda323ace7a81de172`、4 步安装与使用说明；关系链路明示「模拟血压计上报 → 系统（MQTT/HTTP 入库与告警）→ 安伴机器人 App『AI 语音查血压』读到刚上报值」，并说明可同时安装、公网 MQTT Broker 只绑回环 | 通过 |
| 官网演示入口同步加链接 | `#demo` 新增独立横条卡「模拟血压计 App（新增独立包）」与按钮直达 `https://eldercare.0520888.xyz/download/#bp-simulator`；「安装包装载页」卡片与 `#demo` 标题说明同步注明新增独立包，安伴机器人 APK 仍为 2.0.1 | 通过 |
| 公网复测下载 200 且 SHA 与源 APK 一致 | `GET /download/anban-bp-simulator-1.0.0.apk` → 200，`Content-Disposition: attachment; filename="anban-bp-simulator-1.0.0.apk"`，`Content-Type: application/vnd.android.package-archive`，17,399,836 字节，SHA-256 与 `deploy/download/anban-bp-simulator-1.0.0.apk` 及源 Debug APK 完全一致 | 通过 |
| 安伴图标红线不变 | 安伴机器人 `2.0.1` APK 仍为 `cc89c21cafbd1065c48e786ef37986b10068a04e02beb6c8eaadb8a4d8c7c923`（18,732,654 字节，`Content-Disposition: filename="anban-2.0.1.apk"`）；`/download/anban-icon.png` 仍为 `28be192259654234edb6cba5c9c35a0ba110646681f144186b2b7877c785832c`；血压计卡不放置未定版图标作为定版，显式标注「预览版待确认、未定版」 | 通过 |

- **交付文件**：`deploy/download/anban-bp-simulator-1.0.0.apk`（源 APK 副本）、`deploy/download/index.html`、`deploy/www/site/index.html`、`deploy/www/site/site.css`、`deploy/nginx.conf`、`deploy/sync-www.sh`。
- **Nginx 变更**：将原先所有 `.apk` 统一输出 `anban-2.0.1.apk` 文件名的正则 location 改为两个精确 location（分别对应安伴 2.0.1 与血压计 1.0.0），其余 `.apk` 返回 404；已同步运行态 `~/.eldercare-demo/nginx.conf`，`nginx -t` 通过并平滑 reload，仍仅监听 `127.0.0.1:18088`，`/api/system/health` 200，后端 launchd 保活未动。
- **公网硬验收**：`deploy/verify-bp-download-live.mjs` **32/32 PASS**，脱敏证据 `docs/bp-download-public-evidence.txt`（`2026-12-30T14:41:43.866Z`，不记录令牌）；全入口 `/`、`/app/`、`/robot/`、`/download/`、`/iot/`、`/admin/`、`/api/system/health` 均 200；面试主链路 `#1` 最新血压未改动。
- **公网实拍截图**：`docs/screenshots/bp-simulator/04-download-bp-card.png`（430×1200，新增独立卡）、`05-site-demo-entry.png`（1440×900，官网演示入口新链接），生成脚本 `deploy/capture-bp-download-card.mjs`，已同步截图镜像目录；与既有「渲染」截图区分，这两张为公网实拍。
- **红线与积分**：保持 `Hy4.1 flash new 0.03x`，未切更高费率、未加码、未绑卡、未触发 429 频控；**本会话界面显示的已消耗积分工具侧无法读取，不作臆测，请小乐在界面核对**。未读取 Cookie、钥匙串、密码管理器或任何凭证存储。
- **回滚**：恢复 `deploy/nginx.conf` 与 `deploy/download/index.html`、`deploy/www/site/index.html`、`deploy/www/site/site.css` 到 `8447e0a` 并重新 `sync-www.sh` + `nginx -s reload` 即可，不中断现有公网服务；安伴 2.0.1 APK 与图标从未替换。

## 13. 第 5) 条最终门禁：本地测试绿再部署与真实上报回读（2026-12-30 22:52）

按第 5) 条先本地验证、再公网复测与真实上报，验证后已恢复演示基线。开始前 `git status` 核对基线 `d85bca8`，两个既有未跟踪 `.miora` 文件未提交、未删除、未修改。

### 13.1 本地测试与静态验证（部署前绿）

| 范围 | 条件 | 执行结果 |
|---|---|---|
| 新 App `android-bp-simulator/` | `assembleDebug` + 单元测试 | `./gradlew testDebugUnitTest assembleDebug` **BUILD SUCCESSFUL**，JUnit **11/11**（`tests=11 skipped=0 failures=0 errors=0`）；APK `17,399,836` 字节，SHA-256 `e152d4ba449158b33882aeac47ea477e3a077f8c3f3b6ffda323ace7a81de172`，与下载页副本一致 |
| 后端 | 后端改动则 `mvn test` | 自上次 `mvn -B test` **28/28** 通过（提交 `2db75eb`）以来 `backend/` 零改动（`git diff --stat 2db75eb..HEAD -- backend/` 为空）。故本轮**不重跑集成测试**——该套件会写演示库（如 `UPDATE care_task`、`UPDATE service_order`、删除 #1/#4 最新血压 Redis 缓存），重跑不利于面试前基线稳定 |
| H5 / 官网 | 改动则 build / 静态验证 | H5 产物本轮未改动；官网与下载页新增内容通过 `deploy/verify-bp-static-gate.mjs` **28/28 PASS**（脱敏证据 `docs/bp-static-gate-evidence.txt`）：源文件非空、JS/内联脚本语法、新增区块中英双语属性（官网 3 个 / 下载页 21 个）、静态资源引用、官网入口锚点、Nginx 仓库与运行态一致、两包哈希红线 |

### 13.2 公网复测与真实上报回读（脱敏）

`deploy/verify-bp-final-gate.mjs` **28/28 PASS**，脱敏证据 `docs/bp-final-gate-evidence.txt`（`2026-12-30T14:51:38.536Z`；演示令牌仅存内存，证据不含令牌、地址、端口、账号密码或个人信息）：

1. **公网入口**：`/`、`/download/`、`/iot/`、`/api/system/health`（以及 `/app/`、`/robot/`、`/admin/`）全部 200；下载页独立卡与官网 `#demo` 新链接在线。
2. **基线只读**：面试主链路 `#1` 为 `138/86`；演示老人 `#4` / `BP-DEMO-002` 为 `152/96/88`（`IOT:MQTT:BP-DEMO-002`），语音查询读到「152 比 96」。
3. **真实上报**：按血压计 App 同款网关链路先 `POST /iot-api/device/heartbeat`（`online=true`），再 `POST /iot-api/device/report`（`protocol=MQTT`）上报正常值 `136/84/76`；服务端发布 `eldercare/device/BP-DEMO-002/blood-pressure`，订阅端入库 `source=IOT:MQTT:BP-DEMO-002`。
4. **回读验证**：`/api/health/elder/4/latest-blood-pressure` 读到 `136/84`；`/api/voice/query` 读到「最近一次血压为 136 比 84 毫米汞柱」并带「AI 生成说明：」；期间 `#1` 仍为 `138/86`。
5. **恢复基线**：同链路上报 `#4` 验证前值 `152/96/88`，回读最新血压与语音查询均恢复「152 比 96」；`#1` 始终 `138/86`。

- **数据影响说明**：本验证向演示老人 `#4` 新增 2 条演示健康记录（验证 1 条 + 恢复 1 条），恢复上报为偏高值会额外落 1 条家属站内通知记录；最新血压与语音读数已恢复到验证前值，面试主链路 `#1` 未变。演示数据每 6 小时自动重置，真实租户数据不受影响。
- **红线与积分**：保持 `Hy4.1 flash new 0.03x`，未切更高费率、未加码、未绑卡、未触发 429 频控；**本会话界面显示的已消耗积分工具侧无法读取，不作臆测，请小乐在界面核对**。未读取 Cookie、钥匙串、密码管理器或任何凭证存储。
- **回滚**：门禁脚本只新增文件，不改造部署；如需回滚本轮第 4、5) 条，按第 12 节恢复下载页/官网/Nginx 即可，安伴 2.0.1 APK 与图标从未替换。

## 14. 第 6) 条截图预览归档与实拍/渲染标注（2026-12-30 22:56）

按第 6) 条在 `docs/screenshots/bp-simulator-20261230/` 归档 7 张截图及逐张标注清单 `README.md`。开始前 `git status` 核对基线 `071a799`，两个既有未跟踪 `.miora` 文件未提交、未删除、未修改；本机无 `adb` 与 Android 模拟器（`adb not found`、`NO_DEVICES`），**不以渲染图冒充模拟器或真机实拍**。

| 文件 | 内容 | 标注 | 数据来源 |
|---|---|---|---|
| `01-main-sliders-presets.png`（500×1800） | 主界面：适老 LCD 大数字、4 组预设、滑块 + ±2 步进 + 数字输入、老人/设备与来源标注、MQTT/HTTP 模式说明、定时自动上报开关 | **渲染**（Compose/Material3 视觉令牌；非模拟器实拍；图标待确认） | 公网 `/api/users`（ELDER）与 `/api/iot/devices` 真实目录 |
| `02-inflating-countdown.png`（500×1320） | 第一段充气加压 3 秒：圆环与进度条 70%、约 2 秒、取消按钮、防重复点击与锁定提示 | **渲染**（非模拟器实拍；图标待确认） | 「偏高 152/96/88」预设，只读公网目录、零写操作 |
| `03-deflating-countdown.png`（500×1320） | 第二段放气测量 2 秒：圆环与进度条 90%、约 1 秒、取消按钮与锁定提示 | **渲染**（非模拟器实拍；图标待确认） | 同上 |
| `04-report-success-result.png`（500×1800） | 上报成功结果：投递路径、MQTT 主题、记录标记、告警与「已通知家属（演示）」、最新血压与 AI 语音回读一致、「AI 回答」+「AI 生成说明：」 | **渲染 + 真接口联调**（非模拟器实拍；图标待确认） | 真实网关心跳→上报 `#4` / `BP-DEMO-002` / `152/96/88` 与回读 |
| `05-download-bp-card.png`（430×1200） | 下载页 `/download/#bp-simulator` 新增独立 APK 卡 | **公网实拍**（真实线上页面，非 APK 运行截图） | `https://eldercare.0520888.xyz/download/#bp-simulator` |
| `06-site-demo-entry.png`（1440×900） | 官网 `#demo` 新增独立入口直达链接 | **公网实拍**（真实线上页面，非 APK 运行截图） | `https://eldercare.0520888.xyz/` |
| `07-icon-preview.png`（1180×760） | 新 App 安伴风格字形图标 A/B/C 三方案预览 | **渲染 · 待确认 · 未定版** | `docs/bp-simulator-icon-preview.html` |

- **新增可编辑预览稿与脚本**：`docs/bp-simulator-countdown-preview.html`、`deploy/capture-bp-countdown-preview.mjs`（只读公网目录，不写演示库）；并复用 `deploy/capture-bp-simulator-preview.mjs`、`deploy/capture-bp-download-card.mjs`、`deploy/render-bp-simulator-icon-preview.mjs`。原有 `docs/screenshots/bp-simulator/` 保留不动，5 张归档副本与其 SHA-256 完全一致。
- **静态验收**：`deploy/verify-bp-screenshots.mjs` **52/52 PASS**，脱敏证据 `docs/bp-screenshots-evidence.txt`（`2026-12-30T14:56:05.313Z`）：7 张 PNG 与尺寸、清单实拍/渲染逐行标注、无模拟器声明、图标未定版、医疗边界、副本哈希、镜像目录 `~/workspace/eldercare/screenshots/bp-simulator-20261230/` 同步、3 份可编辑预览稿与 4 份生成脚本齐备。
- **诚实边界**：App 界面图均为视觉令牌渲染，未运行 Android 模拟器或真机；真机动画、TTS、失败重试与定时自动上报仍需小乐实测。倒计时屏 `152/96/88` 为预设演示输入，非真实袖带测量；面试主链路 `#1` 最新血压仍为 `138/86`。
- **红线与积分**：保持 `Hy4.1 flash new 0.03x`，未切更高费率、未加码、未绑卡、未触发 429 频控；**本会话界面显示的已消耗积分工具侧无法读取，不作臆测，请小乐在界面核对**。未读取 Cookie、钥匙串、密码管理器或任何凭证存储；公网部署零改动，安伴机器人 `2.0.1` APK 与图标未替换。
