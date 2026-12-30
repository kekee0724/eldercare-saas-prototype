# android-robot（Kotlin 原生工程）

面向助老机器人的 Android 原生 Kotlin 原型，Java 17 + AGP 8.7.3 + Kotlin 2.0.21，compileSdk 35 / minSdk 26。

## 结构
- `MainActivity.kt`：大字首页（亲情通话 / 健康记录 / 语音助手三入口）；亲情通话为入口占位，带点击二次确认大按钮与长按 2 秒确认防误触。
- `HealthRecordActivity.kt`：大字健康记录列表，调用 `GET /health/records` 与 `GET /health/elder/1/latest-blood-pressure`。
- `VoiceAssistantActivity.kt`：`SpeechRecognizer` 语音识别 + `TextToSpeech` 播报，调用 `POST /api/voice/query` 读出最近血压时间与结果；无麦克风/识别失败可文本输入兜底。
- `ApiClient.kt`：`HttpURLConnection + org.json` 轻量 REST 客户端，默认 `http://10.0.2.2:8081/api`（Android 模拟器访问宿主机；真机请改为电脑局域网 IP）。

## 编译方式
需要 Android SDK Platform 35 + JDK 17：
```bash
cd android-robot
./gradlew :app:assembleDebug
```
或使用 Android Studio 打开 `android-robot/` 目录同步并运行到模拟器/真机。

## 验证边界
本机（macOS）未安装 Android SDK（ANDROID_HOME 未设置、无 `~/Library/Android/sdk`），因此**无法在本机完成 Gradle APK 编译验证**；工程结构、Gradle Wrapper、Manifest、布局与 Kotlin 源码均完整，供在具备 SDK 的环境编译。无麦克风或不支持语音识别时，使用文本输入兜底。
