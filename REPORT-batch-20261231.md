# 四 App 整批交付报告（2026-12-31）

> 面向 2026-12-31 13:00 面试演示。基线 `a5b64ea`，本轮六项全部完成；主链路优先保通，公网 `https://eldercare.0520888.xyz` 全程可用。
> 计费口径：2026-12-31 经小乐批准延长额度，继续 Hy4.1 flash new 0.03x，未切更高费率、未绑卡；工作界面不可见具体积分余额，如实说明，不臆测。
> 安全口径：未读取浏览器 Cookie、钥匙串、密码管理器或任何凭证存储；不打印 key、token、真实验证码；未读取或输出任何 `.miora` 文件内容。

## 1. 四 App 版本、大小与 SHA-256（每 App 仅递增一版，新 App 1.0.0）

| 应用 | 工程 / 包名 | 版本 / versionCode | 大小 | SHA-256 | 图标 |
| --- | --- | --- | --- | --- | --- |
| 安伴 | `android-robot` / `com.eldercare.robot` | `2.0.4` / 6 | 18,738,722 字节（17.87 MB） | `4b8b3b5a6c0596bd7a26628f18447a0ff0fec9b9b6febcde3d977c7ec35e0289` | `/download/anban-icon.png` |
| 安伴健康 | `android-bp-simulator` / `com.eldercare.bpsimulator` | `1.1.0` / 2 | 17,312,755 字节（16.51 MB） | `bbd6c5137fa07906c8f6804bdb058f3cf2a55e2ce14f13b4f6c678385684271a` | `/download/anban-health-icon.png` |
| 安伴服务（Anban Service） | `frontend-uniapp` / `com.eldercare.uniapp` | `1.0.2` / 3 | 1,160,725 字节（1.11 MB） | `997b53cb50db514bf8a75620c32c27a8456137e8734324ffa5ea8ebde724e688` | `/download/anban-service-icon.png` |
| 安伴管家（Anban Manager） | `android-admin` / `com.eldercare.admin` | `1.0.0` / 1 | 2,832,803 字节（2.70 MB） | `bf3af8608dc6184b12bc359420b6b60384c67a55d50ca6ca366a81075c8cc627` | `/download/anban-guanjia-icon.png` |

四图标哈希互不相同：`1e35e2b4` / `a385f69e` / `51dedcc2` / `6348faa2`。历史真实 APK 直链与字节全部保留，未编造版本：`anban` 2.0.3 / 2.0.2 / 2.0.1，`health` 1.0.0（曾用名「安伴模拟血压计」），`service` 1.0.1 / 1.0.0（曾用名「安伴家属 / Anban Family」），`admin` 无历史。历史 2.0.1 字节红线校验 `cc89c21c...` 未变。

## 2. ① 安伴登录过期自动恢复

- **实现**：`android-robot/.../data/AuthInterceptor.kt` 拦截 401；先 `POST /api/auth/refresh` 轮换并重放原请求；refresh 失效则读取会话中 `loginPhone`，依次调 `GET /api/public/phone-binding` → `POST /api/auth/sms-code` → `POST /api/auth/elder-login` 自动重登并重放；`synchronized(recoveryLock)` 防并发重复刷新；全部失败才清会话。`TokenStore.updateTokens()` 刷新时保留老人档案与机构。
- **启动过期恢复**：`MainViewModel` 在观察到已有会话后主动请求 `/api/auth/me` 触发 401 自动恢复链路。
- **验收**：公网复测构造 `POST /api/auth/refresh` 轮换成功、旧 refreshToken 作废（401），对应客户端自动重登路径；用户点「重试」一次即可连上。全程不打印 token 与验证码。

## 3. ② 安伴仅手机号登录（家属护工端保留机构选择）

- **删除项**：删除 `TenantTypeScreen.kt`、`TenantOrgScreen.kt`、`SmsCodeScreen.kt`、`WechatDemoScreen.kt`、`TenantSelectionViewModel.kt`，路由仅保留 `phone-login / home / health / voice`；首页「重新选择机构 / 切换机构」改为「重新登录」。
- **预绑定**：新增 `elder_phone_binding`，`13800000001 → T-DEMO-001 / 榕安邻里照护站 / 梁秀兰(id=1) / 家属梁志远(id=2)`；`GET /api/public/phone-binding` 公开只读返回机构与老人，不返回凭证；`POST /api/auth/elder-login` 的 `tenantId` 改为可选，由后台预绑定自动带入；未绑定手机号返回「还没有绑定长辈」人话提示。
- **诚实口径**：登录页明示演示验证码来自真实演示发码接口，正式短信服务商未接通；中英不混排，大字适老。`frontend-uniapp` 家属护工端保留机构类型/机构/手机号验证码登录。

## 4. ③ 安伴健康多指标模拟上报（原模拟血压计改名 + Gemini 定版图标）

- **界面**：`BpSimulatorLogic.Metric` 支持 `BLOOD_PRESSURE`、`BLOOD_GLUCOSE`（空腹/餐后 mmol/L）、`BLOOD_OXYGEN`、`BODY_TEMPERATURE`、`HEART_RATE`；各指标独立范围、滑块/±步进/数字输入、预设、模拟充气放气过程、绑定老人与设备、定时自动上报开关（默认关）、失败保留输入可重试；`strings.xml` 与 mipmap 换为「安伴健康」与 `~/anban-health-icon-gemini.jpg` 派生图标；界面明示「模拟测量·演示数据·非医疗诊断」。
- **上报链路**：`iot-simulator/server.py` 与 `BpRepository` 扩展多指标字段与 `recordType`；MQTT 网关（`eldercare/device/{id}/health` 与 `blood-pressure` 主题）与 HTTP 双通道，上报后回读最新值与语音查询校验。
- **后端**：`health_record` 幂等扩展 `spo2`、`temperature`、`glucose_context`；`HealthService.SUPPORTED_TYPES` 五类枚举入库、按 `recordType` 分键刷新 Redis 最新缓存、范围校验；`HealthController` 新增 `/api/health/elder/{elderId}/latest?recordType=...`；`IotService.evaluateAndNotify()` 按五类阈值生成告警并仅落 `notification` 表家属站内通知（非真实推送）；`VoiceIntentService` 识别血糖/血氧/体温/心率并声明「数值来自数据库真实演示记录，非医疗诊断」。
- **同值与隔离**：`Batch20261231Test` 与公网复测均验证血糖 `6.2`、血氧 `97`、体温 `36.6`、心率 `72` 在最新缓存、历史接口与 AI 语音三处一致；异常血氧 `91%` 触发家属站内通知；长辈本人身份越权上报被 403 拒绝，租户行级隔离未破；血压基线 `138/86` 未被覆盖。

## 5. ④ 安伴家属改名「安伴服务 / Anban Service」

- 小乐新定名称，图标沿用 Gemini 定版家属图 `~/anban-family-icon-gemini.jpg`（派生 `deploy/download/anban-service-icon.png`，SHA `51dedcc2c4006e05ab89b57180acc23d4c4107476ad617c4cd0c4dceaa307435`）。
- 同步位置：`frontend-uniapp/android-shell/app/src/main/res/values/strings.xml`、`values-en/strings.xml`、`src/manifest.json`、`package.json`、`src/i18n/index.ts`、`src/App.vue`、`src/pages/index/index.vue`、`deploy/build-uniapp-apk.sh`、`deploy/download/index.html`、`deploy/www/site/index.html`、`README.md`。
- 公网主内容区旧名「安伴家属 / Anban Family」清零；仅在历史版本记录中保留曾用名说明（1.0.1 / 1.0.0），历史 APK 字节未改。

## 6. ⑤ 安伴管家 Kotlin WebView 壳（`android-admin`）

- 包名 `com.eldercare.admin`，`1.0.0`（code 1），加载 `https://eldercare.0520888.xyz/admin/`；名称「安伴管家」，Gemini 定版管家图标 `~/anban-guanjia-icon-gemini.jpg` 派生。
- 基于 `androidx.activity.ComponentActivity` + WebView：启用 JS/DOM/CookieManager 持久化自身后台会话；仅 `eldercare.0520888.xyz` 域内导航，外链交系统浏览器；文件上传 `ActivityResultContracts.GetContent()`、下载 `DownloadManager`；加载进度条、启动页、人话失败页与重试、返回键后退、横竖屏与青绿主题。
- 接入版本更新检查（启动弹窗、稍后再说 24h、强制更新、离线静默、菜单手动检查与版本记录）。**未硬编码账号、密码或令牌**，登录完全由后台网页完成；未读取浏览器 Cookie、钥匙串或密码管理器。

## 7. ⑥ 版本更新提醒 + 历史记录（四 App）

- **后端公开只读接口**：`GET /api/app-versions/{appKey}/latest?currentVersion=x.y.z`、`GET /api/app-versions/{appKey}/history`；`appKey=anban/health/service/admin`，兼容 `anban-family`、`bp-simulator`、`anban-guanjia` 等旧别名；未知 appKey 404、非法版本 400。
- **字段**：`latestVersion / versionCode / releaseDate / forceUpdate / minSupportedVersion / downloadUrl / sha256 / fileSize / changelog / history / hasUpdate`。`AppVersionService.parseVersion()` 仅接受 `x.y.z`，按三段数值比较，避免 `1.10.0 < 1.9.0` 字符串误判；`app_version` 表由 `/app-versions.json` 幂等 seed，与下载页同数据源，历史仅列真实发布版本。
- **四端入口**：安伴（`AppUpdateManager` + `UpdateViewModel` + `UpdateDialog`）、安伴健康（`AppUpdateManager` + Compose 标题栏「检查更新」+ 版本记录弹窗）、安伴服务/ H5（`src/api/app-version.ts` + `App.vue` 启动弹窗 + 首页「检查更新 / 版本记录」）、安伴管家（菜单与启动检查）。均为稍后再说 24h 不重复、强制更新无稍后按钮、离线静默。
- **下载页**：四卡最新信息与 `<details>` 历史展开由 `/api/app-versions/{appKey}/latest` 与 `/history` 驱动，离线时显示同数据静态快照；中英双语 100 组词条、技术字段 debug 门控。

## 8. 本地测试数字（部署前全绿）

| 检查项 | 结果 |
| --- | --- |
| 后端 `MYSQL_PORT=3307 REDIS_PORT=6380 mvn -B test` | **32 / 32 PASS，0 failures，0 errors** |
| H5 `VITE_API_BASE_URL=... npm run build:h5` | **BUILD SUCCESSFUL** |
| `android-robot` `testDebugUnitTest :app:assembleDebug` | **BUILD SUCCESSFUL** |
| `android-bp-simulator` `testDebugUnitTest :app:assembleDebug` | **BUILD SUCCESSFUL**（含单测） |
| `frontend-uniapp/android-shell` `assembleDebug` | **BUILD SUCCESSFUL**（33 tasks） |
| `android-admin` `testDebugUnitTest :app:assembleDebug` | **BUILD SUCCESSFUL** |
| `aapt2 dump badging` 四 APK | 包名、versionCode、versionName、label 全部与本表一致 |

## 9. 公网复测与证据

- `node deploy/verify-final-release.mjs` → **200 / 200 PASS**，脱敏证据 `docs/final-release-public-evidence.txt`（不含令牌、Cookie、验证码）。
- 覆盖：`/`、`/app/`、`/admin/`、`/iot/`、`/robot/`、`/download/`、`/api/system/health` 全 200；四 appKey `latest` 与 `history` 字段完整、历史数真实、旧别名兼容、分段比较、未知 404、非法版本 400；10 个 APK 直链字节数与 SHA-256 与本地、下载页三方一致；下载页旧名主区清零、中英 100 组、debug 门控；四图标哈希互异；手机号预绑定登录、refresh 轮换与旧 refresh 作废、长辈越权上报 403、多指标上报/缓存/历史/语音同值、异常告警家属通知、血压基线 138/86 不覆盖。

## 10. 截图清单（`docs/screenshots/batch-20261231/`）

| 文件 | 内容 | 标注 |
| --- | --- | --- |
| `01-download-four-apps-zh.png` | 公网下载页中文态四卡（安伴 / 安伴健康 / 安伴服务 / 安伴管家） | 公网实拍 |
| `02-download-four-apps-en.png` | 公网下载页英文态四卡 | 公网实拍 |
| `03-download-history-expanded.png` | 历史版本展开（与版本接口同数据源） | 公网实拍 |
| `04-site-home.png` | 官网中文态首屏 | 公网实拍 |
| `05-h5-home.png` | H5 首页（真接口登录，梁秀兰 138/86、安伴服务品牌） | 公网实拍 |
| `06-four-app-icons-rendered.png` | 四 App Gemini 定版图标对照 | 渲染，非实拍；版本来自真接口 |
| `07-version-api-rendered.png` | 四 appKey 版本接口与下载页同源对照 | 渲染，非实拍；数值来自真接口 |

## 11. 双仓提交与推送

- 主交付提交：`a9ef3f2`（103 files changed，3,793 insertions / 1,163 deletions，包含四 App 源码、后端版本中心与多指标能力、下载页四卡、官网/README、截图与报告主体）；本报告回填提交紧随其后。
- 推送策略：本地攒批后一次推送 GitHub `origin/main` 与 Gitee `gitee/main`，`git ls-remote` 三方核对一致；两个未跟踪 `.miora` 文件未触碰。

## 12. 计费、安全边界与待真机复测项

- **积分**：工作界面不可见具体积分余额，按小乐口径如实说明，不臆测；全程 Hy4.1 flash new 0.03x，未切更高费率、未绑卡。
- **安全**：未读取浏览器 Cookie、钥匙串、密码管理器或凭证存储；不打印 key/token/真验证码；管家壳无硬编码凭证。
- **诚实边界**：模拟测量、演示数据、非医疗诊断；演示验证码来自真实发码接口，正式短信服务商未接通；异常告警仅落家属站内通知，非真实推送；公网 MQTT Broker 仅绑回环。
- **待小乐真机复测**：本机无 `adb`/模拟器，四 APK 的真机安装、登录过期自动重登、多指标上报与定时开关、更新弹窗/稍后再说 24h/强制更新、管家壳文件上传下载与外链跳转需真机实测；截图均为公网实拍或渲染稿，不冒充真机实拍。
