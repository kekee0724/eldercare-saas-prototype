# android-robot（Kotlin + Jetpack Compose 原生工程）

面向助老机器人的 Android 原生客户端，compileSdk 35 / minSdk 26 / JDK 17，AGP 8.7.3 + Kotlin 2.0.21 + Gradle Wrapper 8.9。

## 后端连接与错误提示

- 统一公网入口：`https://eldercare.0520888.xyz/`，所有接口使用相对 `api/...` 路径（见 `data/ApiConstants.kt` 与 `data/ApiService.kt`），不再使用 `10.0.2.2` 或任何本机端口。
- 启动时自动调用 `POST api/auth/demo-login` 获取演示令牌，由 `AuthInterceptor` 附带 `Authorization: Bearer`；令牌过期时静默重新登录并重试一次。
- 断网、超时、限流、服务异常统一映射为老人可读文案（「暂时连不上服务，请检查手机网络后稍后再试。」「服务响应有点慢，请稍等一下再点重试。」等），界面不显示 IP、端口、状态码、异常堆栈或技术栈名称；健康数据来源 `IOT:MQTT:...` 展示为「血压计」。

## 界面与交互

- `ui/theme/Theme.kt`：与产品官网 `deploy/www/site/site.css` 共用的视觉令牌 `--brand #0F766E`、`--brand-2 #14B8A6`、`--brand-dark #0B5A54`、`--bg #F4F7F6`、`--soft #E7F5F2`、`--line #DCE7E4`、`--warn #B45309`，卡片圆角 16dp、按钮圆角 12dp、图标胶囊圆角 16dp。
- `ui/HomeScreen.kt`：大字适老首页，默认开启大字模式（可切换），服务连接状态卡与亲情通话 / 健康记录 / 语音助手 3 个大卡片入口；亲情通话点击弹出大按钮二次确认防误触。
- `ui/HealthScreen.kt`：最近一次血压大字卡片与健康记录列表，断网时展示 Room 离线缓存并明确标注「不是最新结果」。
- `ui/VoiceScreen.kt`：`SpeechRecognizer` 语音识别 + `TextToSpeech` 播报，调用 `POST api/voice/query`，无语音识别或麦克风权限时可直接文字查询。

## Activity / Fragment 说明

`MainActivity` 是全应用唯一 `androidx.activity.ComponentActivity`，通过 `setContent` 承载 `AppNavigation`（Navigation Compose）与 3 个 Compose 页面；已移除旧版 XML 布局与 `AppCompatActivity` 多 Activity 结构。若需接入既有 Fragment 宿主，可在 Fragment 中放置 `ComposeView` 并调用 `AppNavigation`，无需改写页面代码。

## 实际使用的技术栈

| 层次 | 实际使用 | 用途 |
| --- | --- | --- |
| 语言与界面 | Kotlin、Jetpack Compose、Material3、Material Icons Extended | 声明式大字适老界面与 Material3 组件 |
| 导航 | Navigation Compose | 首页 / 健康记录 / 语音助手 3 页路由 |
| 状态架构 | MVVM（ViewModel + StateFlow）、Coroutines + Flow | 页面状态、异步请求与设置持久化监听 |
| 依赖注入 | Hilt | 网络、数据库、存储与 ViewModel 注入 |
| 网络 | Retrofit、OkHttp、Gson | 公网相对 `api/` 请求与令牌刷新拦截器 |
| 本地缓存 | Room | 健康记录离线缓存，断网降级 |
| 设置与会话 | DataStore Preferences | 令牌与大字模式开关 |
| 语音 | Android `SpeechRecognizer`、`TextToSpeech` | 语音识别与播报 |

未使用 Coil（无网络图片加载）、未保留 XML 布局与 Fragment（见上文桥接说明）。

## 编译与预览

```bash
cd android-robot
export ANDROID_HOME=/Users/xiaole/eldercare-saas-prototype/.runtime/android-sdk
./gradlew :app:assembleDebug
```

产物：`app/build/outputs/apk/debug/app-debug.apk`（`applicationId=com.eldercare.robot`、`versionCode=2`、`versionName=2.0.0`）。

**发布边界（补充十三）**：本轮仅完成本地 `assembleDebug` 编译验证与新界面预览截图（`docs/screenshots/android-preview/`），**未替换下载页 APK**；需小乐确认界面后方可更新 `deploy/` 下的 APK 与校验值。
