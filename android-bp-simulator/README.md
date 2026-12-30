# 安伴 · 模拟血压计（独立 Android 演示 App）

面向面试演示的独立 Android 工程，包名 `com.eldercare.bpsimulator`，版本 `1.0.0`（versionCode 1）。**不修改** `android-robot/`、安伴 `2.0.1` APK、下载页或公网部署。图标为安伴风格字形预览实现，**待小乐确认，未定版**。

## 功能

- 适老 LCD 大数字读数（收缩压 / 舒张压 / 心率）。
- 数值调节：滑块 + `−`/`+` 步进（±2）+ 数字输入框；范围为收缩压 `60–260`、舒张压 `40–160`、心率 `40–180`，且收缩压须大于舒张压；越界或倒挂会实时给出老人可读提示并禁止上报。
- 异常预设一键填：`正常 128/82/72`、`偏高 152/96/88`、`危急 182/112/112`、`偏低 85/55/60`。
- 两段充气倒计时动画：第一段充气加压 3 秒 → 第二段放气测量 2 秒，总倒计时与阶段进度显示，可取消，测量中防重复点击。
- 老人/设备选择：启动时从公网真实接口 `GET /api/users`（过滤 `role=ELDER`）与 `GET /api/iot/devices` 拉取演示目录，支持「刷新目录」；拉取失败或为空时内置演示目录兜底，并在界面显式标注来源（「公网目录」/「内置演示目录兜底（未连上公网目录）」）。内置兜底目录为 `#1 梁秀兰`、`#4 郑瑞昌` 与 `BP-DEMO-001`/`BP-DEMO-002`；公网目录返回全部 ELDER 与设备。
- 上报模式选择（默认公网 `https://eldercare.0520888.xyz`，默认 `MQTT`），**先心跳再上报**：
  - `MQTT（默认·网关）`：`POST /iot-api/device/heartbeat` → `POST /iot-api/device/report`（`protocol=MQTT`），服务端发布到回环 MQTT 主题 `eldercare/device/{deviceId}/blood-pressure` 并由订阅端入库；公网 MQTT Broker 只绑回环，**手机不直连 MQTT TCP**。
  - `HTTP（直连）`：`POST /api/iot/heartbeat` → `POST /api/iot/readings` 直连后端 HTTP 接口入库；与 MQTT 模式最终写入同一演示库，差异仅在是否经服务端 MQTT 主题。
- 一键测量并上报：成功后回读 `/api/health/elder/{id}/latest-blood-pressure` 与 `/api/voice/query` 验证读到刚上报的数值，界面显示投递路径、记录标记、回读结果；命中阈值时显示「已通知家属（演示）：家属站内通知记录 N 条，仅站内记录，非真实推送」，未命中显示未触发说明，并保留「非医疗诊断依据」标注。
- 失败保留填写与重试：上报失败不清空老人、设备、模式与三项数值，错误卡提供「重试上报」按钮，错误文案老人可读且不暴露地址、端口、状态码或堆栈。
- 定时自动上报（可选）：开关明确，**默认关闭**；可选 `1 / 5 / 15 分钟` 间隔，显示下次自动测量倒计时与已自动上报次数；测量进行中跳过本轮，关闭开关立即停止。
- 设备语音合成朗读测量结果（可关闭）；`AI 语音查血压` 调用 `POST /api/voice/query`，展示「AI 回答」与「AI 生成说明」。
- 错误文案老人可读，不暴露地址、端口、状态码、异常堆栈或技术栈；演示会话仅存内存，不读取或写入任何本机凭证存储。

## 构建与测试

```bash
export ANDROID_HOME=/Users/xiaole/eldercare-saas-prototype/.runtime/android-sdk
export ANDROID_SDK_ROOT="$ANDROID_HOME"
cd android-bp-simulator
./gradlew testDebugUnitTest assembleDebug
```

产物：`app/build/outputs/apk/debug/app-debug.apk`。当前版本单元测试 11/11 通过，APK `17,399,836` 字节，SHA-256 `e152d4ba449158b33882aeac47ea477e3a077f8c3f3b6ffda323ace7a81de172`。

## 公网下载（新增独立卡）

- 下载页：`https://eldercare.0520888.xyz/download/#bp-simulator`，直链 `https://eldercare.0520888.xyz/download/anban-bp-simulator-1.0.0.apk`；官网 `#demo` 演示入口同步提供直达链接。
- 与安伴机器人 App 的关系：血压计上报 → 系统（MQTT/HTTP 入库与告警）→ 安伴机器人 App「AI 语音查血压」读到刚上报值；两者包名不同、可同时安装，本轮不替换安伴机器人 `2.0.1` APK 与图标。
- 图标仍为预览版待确认、未定版；公网验收 `deploy/verify-bp-download-live.mjs`（32/32 PASS），证据 `docs/bp-download-public-evidence.txt`。

## 演示边界

老人、设备与数值均为演示数据；两段充气/放气动画为手机端模拟；公网 MQTT Broker 只绑回环，手机不直连 MQTT TCP，两种模式均通过公网 HTTPS 接口完成，最终写入同一演示库；告警仅落家属站内通知记录，非真实推送，非医疗诊断依据。上报会写入演示库，演示前请确认可覆盖最新血压缓存；定时自动上报默认关闭，开启后会按间隔持续写入，请在面试演示结束后及时关闭。
