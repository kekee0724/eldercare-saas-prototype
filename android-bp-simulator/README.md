# 安伴 · 模拟血压计（独立 Android 演示 App）

面向面试演示的独立 Android 工程，包名 `com.eldercare.bpsimulator`，版本 `1.0.0`（versionCode 1）。**不修改** `android-robot/`、安伴 `2.0.1` APK、下载页或公网部署。

## 功能

- 适老 LCD 大数字读数（收缩压 / 舒张压 / 心率）、袖带充气与放气动画、5 秒倒计时、可取消。
- 演示老人 `#1 演示老人甲` / `#4 演示老人丁` 与设备 `BP-DEMO-001` / `BP-DEMO-002` 联动选择；`HTTP` / `模拟 MQTT` 通道标记。
- 4 组预设（正常 128/82/72、偏高 152/96/88、危急 182/112/112、偏低 85/55/60）与自定义滑块。
- 模拟测量完成后调用真实公网 `POST /api/iot/readings`，写入 MySQL 健康记录、刷新 Redis 最新值缓存、更新设备心跳并按需落家属站内通知；界面展示上报结果与告警标题。
- 设备语音合成朗读测量结果（可关闭）；`AI 语音查血压` 调用 `POST /api/voice/query`，展示「AI 回答」与「AI 生成说明」。
- 错误文案老人可读，不暴露地址、端口、状态码、异常堆栈或技术栈；演示会话仅存内存，不读取或写入任何本机凭证存储。

## 构建与测试

```bash
export ANDROID_HOME=/Users/xiaole/eldercare-saas-prototype/.runtime/android-sdk
export ANDROID_SDK_ROOT="$ANDROID_HOME"
cd android-bp-simulator
./gradlew testDebugUnitTest assembleDebug
```

产物：`app/build/outputs/apk/debug/app-debug.apk`。

## 演示边界

老人、设备与数值全虚构；充气动画为手机端模拟，`模拟 MQTT` 仅为上报记录标记，实际均经公网 HTTP 接口上报；告警仅落家属站内通知记录，非真实推送，非医疗诊断依据。`POST /api/iot/readings` 会写入演示库，演示前请确认可覆盖最新血压缓存。
