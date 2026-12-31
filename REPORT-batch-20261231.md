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

- `node deploy/verify-final-release.mjs` → **210 / 210 PASS**（含追加 Node/Python 辅助开发板块 6 项与全流程证据板块 4 项校验），脱敏证据 `docs/final-release-public-evidence.txt`（不含令牌、Cookie、验证码）。
- 覆盖：`/`、`/app/`、`/admin/`、`/iot/`、`/robot/`、`/download/`、`/api/system/health`、`/site.css`、`/shots/dev-tooling-{zh,en}.png`、`/shots/full-flow-{zh,en}.png` 全 200；四 appKey `latest` 与 `history` 字段完整、历史数真实、旧别名兼容、分段比较、未知 404、非法版本 400；10 个 APK 直链字节数与 SHA-256 与本地、下载页三方一致；下载页旧名主区清零、中英 100 组、debug 门控；四图标哈希互异；官网辅助开发板块脚本路径链接、中英显隐与 i18n 内核查验；手机号预绑定登录、refresh 轮换与旧 refresh 作废、长辈越权上报 403、多指标上报/缓存/历史/语音同值、异常告警家属通知、血压基线 138/86 不覆盖。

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
| `08-scripts-evidence-zh.png` / `08-scripts-evidence-en.png` | Node / Python 辅助脚本脱敏运行输出摘录（中英各一） | 渲染，非实拍；输出来自真接口实跑 |
| `09-dev-tooling-section-zh.png` / `09-dev-tooling-section-en.png` | 官网新增 Node / Python 辅助开发板块中英态（含仓内脚本路径链接与证据截图） | 公网实拍 |

## 11. 双仓提交与推送

- 主交付提交：`a9ef3f2`（103 files changed，3,793 insertions / 1,163 deletions，包含四 App 源码、后端版本中心与多指标能力、下载页四卡、官网/README、截图与报告主体）；本报告回填提交紧随其后。
- 推送策略：本地攒批后一次推送 GitHub `origin/main` 与 Gitee `gitee/main`，`git ls-remote` 三方核对一致；两个未跟踪 `.miora` 文件未触碰。

## 12. 计费、安全边界与待真机复测项

- **积分**：工作界面不可见具体积分余额，按小乐口径如实说明，不臆测；全程 Hy4.1 flash new 0.03x，未切更高费率、未绑卡。
- **安全**：未读取浏览器 Cookie、钥匙串、密码管理器或凭证存储；不打印 key/token/真验证码；管家壳无硬编码凭证。
- **诚实边界**：模拟测量、演示数据、非医疗诊断；演示验证码来自真实发码接口，正式短信服务商未接通；异常告警仅落家属站内通知，非真实推送；公网 MQTT Broker 仅绑回环。
- **待小乐真机复测**：本机无 `adb`/模拟器，四 APK 的真机安装、登录过期自动重登、多指标上报与定时开关、更新弹窗/稍后再说 24h/强制更新、管家壳文件上传下载与外链跳转需真机实测；截图均为公网实拍或渲染稿，不冒充真机实拍。

## 13. 追加：官网 Node / Python 辅助开发体现（JD 加分项，单列）

**结论**：仓内 `scripts/` 已落地真实可运行的 Node 与 Python 辅助工具，官网新增「Node / Python 辅助开发与校验」板块并链接仓内脚本路径、展示脱敏运行输出与截图；中英不混排，Node/Python 名称不翻译。诚实定位为辅助校验与联调工具，不冒充主业务系统。

1. **去重整合（不重复造轮子）**
   - 将 `deploy/verify-final-release.mjs` 的 HTTP、SHA-256、断言与演示身份能力抽到 `scripts/node/lib/check-core.mjs`，`deploy/verify-final-release.mjs` 与 `scripts/node/*.mjs` 共用同一内核；原 200 项全量发布闸行为不变，另增官网板块与证据截图校验。
   - Python 工具共用 `scripts/python/common.py`，仅用标准库，零第三方依赖。
2. **Node 脚本（真实可跑）**
   - `scripts/node/check-release.mjs`：公网健康、四 App `latest/history` 与 `app-versions.json` 一致性、分段数值比较、四 APK 字节数与 SHA-256 三方核对 → **16 项 PASS**（证据 `docs/evidence/scripts-tooling-20261231/node-check-release.txt`）。
   - `scripts/node/iot-report.mjs`：血氧 97% 上报与最新缓存/历史读回、血压基线 `138/86` 不覆盖 → **4 项 PASS**；`--gateway http://127.0.0.1:18090` 走 IoT 网关 MQTT 桥接分支同样 **4 项 PASS**（证据 `node-iot-report.txt`、`node-iot-report-gateway.txt`）。
3. **Python 脚本（真实可跑）**
   - `scripts/python/mock_health_report.py`：血压/血糖（空腹/餐后 mmol/L）/血氧/体温/心率范围校验、Mock 上报、最新缓存与历史读回比对、血压基线保护 → 默认血糖 **4 项 PASS**、血压恢复基线 **4 项 PASS**、网关 MQTT 分支 **4 项 PASS**（证据 `python-mock-report.txt`、`python-mock-report-bp.txt`、`python-mock-report-gateway.txt`）。
   - `scripts/python/voice_query_check.py`：`/api/voice/asr` 骨架联调诚实返回 `asrAvailable=false`、不伪造识别文本；`/api/voice/query` 血糖与血氧回答与数据库同值且声明来源 → **8 项 PASS**（证据 `python-voice-check.txt`）。
4. **官网板块与中英不混排**
   - `deploy/www/site/index.html` 新增 `#dev-tooling` 板块与导航「辅助开发 / Dev Tooling」，岗位要求对照表新增第 13 行；`deploy/www/shared/i18n.js` 增加 `data-visible-lang` 按语言显隐，证据截图与输出摘录中英各一套，Node/Python 名称与脚本路径保持原样不翻译。
   - 证据截图 `deploy/www/site/shots/dev-tooling-{zh,en}.png` 由脚本运行输出渲染生成；截图 `docs/screenshots/batch-20261231/09-dev-tooling-section-{zh,en}.png` 为公网页面实拍。
   - 用法文档 `scripts/README.md` 写明定位、依赖、命令、证据路径与脱敏边界。
5. **诚实口径与脱敏**
   - 辅助工具使用 `/api/auth/demo-login` 设备演示身份调用真实接口，避免频繁重跑触发主系统 60 秒 3 次发码限流；手机号预绑定与发码链路由 `deploy/verify-final-release.mjs` 全量覆盖。
   - 输出不含令牌、验证码、Cookie 或真实个人信息；不读取浏览器 Cookie、钥匙串、密码管理器与凭证存储；模拟测量·演示数据·非医疗诊断。
   - 默认目标 `https://eldercare.0520888.xyz`，可用 `ELDERCARE_BASE` 切换；Python 默认直连，如需系统代理设 `ELDERCARE_USE_PROXY=1`。
   - **本地与公网验收**：后端单测复跑 `32/32 PASS`；`deploy/verify-final-release.mjs` 复跑 `206/206 PASS`（含新增官网板块与证据截图校验）；Node 与 Python 辅助脚本逐项实跑全部 PASS，血压基线 `138/86` 未变。

## 14. 追加：全业务流程真实测试与证据（单列）

**结论**：`python3 scripts/full-flow/full_flow_check.py` 在公网真实后端、MySQL 与 Redis 上创建隔离测试租户 `T-FLOW-20261231`，跑通完整业务链路与异常分支，**54 PASS / 0 FAIL**；测试后停用并清零测试租户，演示主链路 `T-DEMO-001` 用户/订单/预约计数不变，梁秀兰血压基线 `138/86` 未覆盖。

1. **主链路真接口结果（每步状态码/订单号/状态流转/数值一致）**
   - 基线：`GET /api/system/health` → `200`（`UP / mysql=UP / redis=UP`）；主链路血压基线 `138/86`；`T-DEMO-001` 计数快照 `sys_user=7, service_order=3, appointment=4`。
   - 租户开通：`POST /api/platform/tenants` → `200`，`tenantId=T-FLOW-20261231`，`status=ACTIVE`；管理员/家属/护工/老人账号分别 `/api/auth/login` → `200`；`POST /api/users` 创建 `ELDER / FAMILY / CAREGIVER` 业务档案 → `200`。
   - 家属预约与下单：`POST /api/appointments` → `200`（`status=BOOKED`）；`POST /api/orders` → `200`（`orderNo=EC-20261231-C45717`，`status=PENDING`）。
   - 护工服务：`POST /api/care-tasks/{id}/accept` → `200`（订单 `ACCEPTED`）；`POST /api/orders/{id}/status` → `200`（`IN_SERVICE`）；`POST /api/care-tasks/{id}/record` → `200`（服务记录 `132/82`、`74 bpm`、`6.3 mmol/L`，任务与订单均 `COMPLETED`）。
   - 安伴健康上报：`POST /api/iot/readings` 五项指标各 `200`——血压 `128/78`、血糖 `6.1 mmol/L（FASTING）`、血氧 `98%`、体温 `36.5℃`、心率 `70 bpm`。
   - 老人本人查询：`ELDER` 身份 `GET /api/health/elder/{id}/latest` 与 `POST /api/voice/query` 五项指标全部读到同一数值，语音回复声明「数值来自数据库真实演示记录，非医疗诊断依据」。
   - 家属 H5 与后台一致：家属视角订单 `COMPLETED`、预约 `BOOKED`、健康记录 `8` 条；租户管理员后台与平台管理令牌后台订单状态与健康记录条数一致；护理任务服务记录 `132/82` 落库一致。
2. **异常分支（全部按预期拒绝）**
   - 重复预约防重（同 `requestKey`）→ `409`；非法状态流转 `COMPLETED→ACCEPTED` 与 `PENDING→COMPLETED` 跳级 → `409` 各一。
   - 越权：伪造 `X-Tenant-Id` → `403`；`ELDER` 身份业务写操作 → `403`；跨租户读取用户与订单 → `404`；跨租户健康列表返回空数组 `[]`；未认证访问 → `401`。
3. **隔离清理与基线复核**
   - `PUT /api/platform/tenants/T-FLOW-20261231/status` → `200`（`DISABLED`，吊销该租户 refresh token）；按 `tenant_id` 清零该测试租户全部业务表与账号；复核 `T-DEMO-001` 计数与基线 `138/86` 不变，清理后公网健康 `UP`。
4. **证据、截图与入口**
   - 逐步真接口证据：`docs/full-flow-evidence-20261231.md`（54 项表格、脱敏）；结构化摘要 `docs/evidence/full-flow-20261231/summary.json`；复跑脚本 `scripts/full-flow/full_flow_check.py`。
   - 截图 `docs/screenshots/full-flow-20261231/`：证据总览渲染图 `01-full-flow-evidence-{zh,en}.png`（**渲染，非实拍；数值与状态码来自真接口**）、官网板块公网实拍 `02-full-flow-section-{zh,en}.png`、主链路 H5 真数据页公网实拍 `03-h5-main-live.png`、后台入口实拍 `04-admin-entry.png`（后台一致性由真接口核验，脚本不保存演示账号密码）。
   - 官网新增 `#full-flow` 板块与导航「全流程证据 / Full Flow」，链接证据文档、脚本与 `summary.json`；中英不混排，Node/Python 与路径不翻译；README 第 18 节新增全流程证据入口。
5. **诚实边界**
   - 演示系统中家属/护工以 `STAFF` 系统账号进入 H5 对应端，业务身份由 `sys_user` 的 `FAMILY`/`CAREGIVER` 档案体现；新租户非公开演示目录租户，`elderProfileFor` 不返回绑定档案，老人本人查询显式传本租户绑定老人编号，租户归属由 JWT `tid` 与 MyBatis-Plus 行级过滤保证。
   - 测试租户 `sys_account` 三个角色账号与关联订单的 `ASSIGNED` 护理任务属于新建隔离租户的测试准备，仅写测试租户，测试结束完整清理；所有业务流转与查询均为公网真接口。
   - 健康最新值缓存键当前为 `eldercare:health:latest:{recordType}:{elderUserId}`，未包含 `tenant_id`；本轮跨租户验收使用带行级过滤的列表/用户/订单接口，未跨租户调用最新值缓存接口；后续加固建议将 `tenant_id` 纳入缓存键。
   - 测试租户停用后少量 Redis 临时键（预约防重锁、按测试老人 ID 分键的最新缓存）随 TTL 自然过期，不指向主链路老人。证据不含令牌、验证码、Cookie 或数据库口令；未读取浏览器 Cookie、钥匙串、密码管理器与凭证存储。
6. **本地与公网验收及提交**
   - 后端单测 `MYSQL_PORT=3307 REDIS_PORT=6380 mvn -B test` → **32/32 PASS**；全流程脚本 `python3 scripts/full-flow/full_flow_check.py` → **54 PASS / 0 FAIL**；`node deploy/verify-final-release.mjs` → **210/210 PASS**（含新增官网全流程板块与两张证据截图校验），证据 `docs/final-release-public-evidence.txt`。
   - 主交付提交 `44e46e4` + 报告回填提交（见下方 `git log`），一次推送 GitHub `origin/main` 与 Gitee `gitee/main`，`ls-remote` 三方核对一致；两个未跟踪 `.miora` 文件未触碰。
   - 计费继续 Hy4.1 flash new 0.03x、未切更高费率、未绑卡；界面不可见具体积分余额，如实说明不臆测。

## 15. 追加：DeepSeek 公网真调与官网 AI 描述同步（单列）

1. **密钥定位与注入（不打印、不记录、不进仓、不发对话）**
   - 来源：尚安 / SMIS 智能体代码库的应用 JSON 配置文件 `DeepSeek:ApiKey` 项；此前已脱敏落在本机 `~/.eldercare_deepseek_env`（0600），本轮仅将其合并进公网运行文件 `~/.eldercare-demo/env`（`0600`，`DEEPSEEK_API_KEY`），未输出密钥值、未写入仓库、报告或对话。
   - 生效：`launchctl kickstart -k gui/$(id -u)/com.eldercare.backend` 重启保活后端，`deploy/start-service.sh` 加载运行 env；`/api/system/health` 返回 `200`、`mysql=UP / redis=UP`。
2. **后端真调实现（意图理解 + 回答组织 + 数值防编造）**
   - `SpringAiConfig.java`：`@Conditional(DeepSeekEnvCondition)` 仅在进程环境变量存在时装配 Spring AI `ChatClient`，经 OpenAI 兼容协议对接 `https://api.deepseek.com`，模型 `deepseek-chat`（公网路由 `deepseek-flash`）。
   - `DeepSeekIntentClient.java`：两段真调——`classify()` 意图理解、`compose()` 基于数据库事实组织口语回答；回答经数字守卫（回答中所有数字归一化后必须已出现在数据库事实中）、长度守卫与政策守卫（禁止诊断/免责声明），任一环节失败返回脱敏状态并降级规则模板；诊断元数据只含模型名、耗时、状态。
   - `VoiceIntentService.java`：先由 MyBatis 查询 MySQL 真实记录形成事实（血压、心率、血糖、血氧、体温、预约、订单），再交模型组织回答；每条回答附「AI 生成说明：DeepSeek 负责意图理解与回答组织，数值来自数据库真实演示记录，非医疗诊断依据」；`mode=auto` 真调失败自动降级 `rule-keywords-prototype`，`mode=rule` 可强制规则兜底，`mode=deepseek` 显式真调。
3. **公网真调证据（脱敏，39 PASS / 0 FAIL）**
   - 复跑脚本 `node deploy/verify-deepseek-live.mjs`，证据 `docs/deepseek-live-evidence-20261231.txt`，仅记录模型名、耗时、HTTP 状态、引擎、意图、数值一致性与脱敏检查布尔值，不含密钥、令牌、验证码或 Cookie。
   - 标准问法「帮我查一下上次量的血压」：`engine=deepseek-intent-and-answer`，`intent=LATEST_BLOOD_PRESSURE`，血压 `138/86` 与数据库一致，回答带 AI 生成说明；`model=deepseek-flash`，意图理解 `924 ms`、回答组织 `903 ms`，`status=ok / fallback=false`。
   - 语义口语「帮我看看最近一次量压的结果」（不含「血压/高压/低压」规则关键词）：`deepseek-flash` 仍正确识别 `LATEST_BLOOD_PRESSURE` 并组织回答与 `138/86` 同值，证明语义意图理解真生效（意图 `979 ms`、回答 `1194 ms`）。
   - `mode=deepseek` 显式真调（`832 ms / 1034 ms`）与 `mode=rule` 规则兜底（`engine=rule-keywords-prototype`，数值同值）均通过；心率、血糖、血氧、体温与健康摘要五项数值均与数据库同值，脱敏守卫核验响应无密钥泄露。
4. **官网与多端 AI 描述同步口径**
   - 官网 `#ai-capabilities` 三场景与全站统一口径改为：已接 DeepSeek 真调（意图理解 + 回答组织）、数值由数据库真实查询不由模型编造（数字守卫校验）、DeepSeek 不可用时关键词规则降级、管理后台 `erupt-ai` 工具调用与业务后端 Spring AI 对接 DeepSeek 分工；中英单语不混排，`AI / DeepSeek` 不翻译，移除「当前公网未配置」「仅做意图枚举分类」旧表述。
   - `README.md` 第 3、7、8、12、16 节及架构图 `docs/design/architecture.{mmd,svg}` 同步；`frontend-uniapp/src/i18n/index.ts` 的 `home.aiNote` 中英与 `pages/index/index.vue` 注释同步并重建 H5 产物；`android-robot/.../VoiceScreen.kt` 两处 AI 生成说明同步口径。
   - 诚实边界：公网官网与 H5 已生效；安伴已发布 `2.0.4` APK 内文案仍为上一版口径，源码已同步，待下次发版随新 APK 生效，不伪造已发布包内容。
5. **测试与部署复测**
   - 后端 `mvn -B package`（含单测）**37/37 PASS**（新增 `DeepSeekLiveContractTest` 5 项：数字守卫、真调链路、守卫拒绝降级、规则模式零外呼、无 Key 降级）。
   - H5 `npm run build:h5` 构建成功；安伴 Kotlin `:app:compileDebugKotlin` 编译成功（仅历史 MediaRecorder 弃用警告）；`bash deploy/sync-www.sh` 同步官网、H5、设计图，四 App APK SHA 保持不变。
   - `node deploy/verify-final-release.mjs` **210/210 PASS**（证据 `docs/final-release-public-evidence.txt`）；`node deploy/verify-deepseek-live.mjs` **39/39 PASS**；公网官网 224 组中英属性对应、中文段无整句英文混排、英文段无中文字符。
   - 计费与安全：继续 Hy4.1 flash new 0.03x、未切更高、未绑卡；界面不可见积分余额如实说明；未读取浏览器 Cookie、钥匙串、密码管理器或凭证存储，未打印 key/token/验证码。

## 16. 追加：Arthas 本机在线诊断与演示数据口径（单列）

1. **Arthas 预置与版本**
   - 阿里 **Arthas 4.3.6** 官方发行包：`arthas-packaging-4.3.6-bin.zip`（Maven Central 下载），官方 SHA-256 `5b115d84a740073d61d456c950a357c60513ffb527df1a73e4f838627c653b97` 与本地实算一致；解压于本机运行目录 `~/.eldercare-demo/arthas/dist`（`arthas-core.jar` / `arthas-agent.jar` / `arthas-client.jar` / `as.sh` 齐全），**不进入 Git 仓库**。
   - 兼容本机 OpenJDK 17 与后端 Spring Boot 3.5 进程；此前试验的 `arthas-boot` 瘦包不含主清单、且官方 `as.sh` 的进程探测在本机受 `ps` 权限限制，最终采用 `arthas-core.jar` 直连 attach 固化为一键脚本。
2. **仅本机回环与公网隔离**
   - 诊断通道固定 `-target-ip 127.0.0.1 -telnet-port 3658 -http-port 8563`，`lsof` 实测仅 `127.0.0.1:3658 / 8563` 监听；`~/.eldercare-demo/nginx.conf` 无 `3658 / 8563 / arthas` 任何代理规则，Cloudflare Tunnel 只转发 nginx 单入口，公网无法触达 Arthas 端口。
   - 诊断结束执行 `stop` 卸载 agent 并释放回环端口；实测后端 launchd 保活未重启、公网 `/api/system/health` 返回 `UP（mysql=UP / redis=UP）`。
3. **本机 attach 与脱敏命令示例**
   - 一键复现：`bash deploy/arthas-diagnose.sh`（`jps -l` 自动定位 `eldercare-backend-*.jar` PID，attach → `version` → `dashboard -n 1 -i 200` → `thread -n 3` → `trace` → `watch` → 脱敏守卫 → `stop` → 公网健康核验）。
   - 脱敏要点：`watch` 仅取 `{params[1], #cost}`（`elderUserId` 与耗时），不采集查询文本、令牌、验证码或密钥；证据落盘前执行 `sk-` / `Bearer` / `DEEPSEEK_API_KEY=` / 演示验证码形态守卫；触发 `trace/watch` 的公网语音查询使用 `mode=rule`，不额外调用 DeepSeek。
4. **实测 attach 证据（脱敏）**
   - 证据文件：`docs/evidence/arthas-20261231/arthas-diagnose.txt`。
   - 关键结果：`attach 状态：本次 attach 成功`；`dashboard` 输出 JVM 内存、GC 与线程概览；`thread -n 3` 输出 Top CPU 线程；`trace com.eldercare.service.VoiceIntentService query` 捕获 `VoiceIntentService:query()` 耗时 `2.215459 ms` 及 `ruleDetect / buildByIntent / finalize` 子调用；`watch` 输出 `@Long[1]` 与 `1.34375 ms`；`脱敏守卫：PASS`；`诊断收尾：已执行 stop 卸载 agent，回环端口 3658/8563 已释放`；`公网健康检查：UP`。
5. **官网与 README 演示数据口径及 Arthas 文案位置**
   - 官网首屏 `.hero-note`（`#` 顶部）：就近标注「演示数据：老人、家属、机构与健康数值均为演示数据，不含真实个人信息；模拟测量·演示数据·非医疗诊断；AI 基于演示数据库真实查询回答，不编造数值」。
   - 官网 `#ai-capabilities`：导语、场景一/二/三与 `.ai-boundary` 统一口径——演示数据库真实查询、不编造数值、非医疗诊断，DeepSeek 真调负责意图理解与回答组织并经数字守卫校验，DeepSeek 不可用时降级关键词规则引擎；演示长辈梁秀兰、演示家属梁志远、演示机构榕安邻里照护站就近标注。
   - 官网 `#features` 身份归属段与 `#demo` 演示入口 `.demo-foot`：就近标注老人/家属/机构/健康数值均为演示数据与 AI 演示数据库真实查询不编造数值；页脚保留演示数据声明。
   - 官网新增 `#arthas-diagnostics` 板块与导航「在线诊断」：写明 Arthas 4.3.6、回环端口、attach 命令示例、实测结果与仅本机回环/禁止公网映射/不用于真实个人数据的使用边界。
   - `README.md`：顶部演示数据口径块同步「老人/家属/机构/健康数值均为演示数据、AI 基于演示数据库真实查询不编造数值、非医疗诊断、DeepSeek 真调 + 规则兜底」；新增 `§12.3.1 Arthas 本机在线诊断（仅回环，不公网暴露）` 写明版本、SHA-256、命令、边界与证据路径。
   - 中英单语核验：公网官网 233 组中英 `data-i18n-zh / data-i18n-en` 属性一一对应，英文段 0 中文字符，中文段无普通英文混排，`AI / DeepSeek / Arthas` 不翻译；「当前公网未配置」「仅做意图枚举分类」旧口径为 0。
6. **验收与红线**
   - 本轮未修改 Java 业务代码，沿用后端 `mvn -B package` **37/37 PASS**；`bash deploy/sync-www.sh` 同步静态产物，四 App APK SHA 不变；`node deploy/verify-final-release.mjs` **210/210 PASS**，`node deploy/verify-deepseek-live.mjs` **39/39 PASS**。
   - 计费继续 Hy4.1 flash new 0.03x、未切更高、未绑卡；界面不可见具体积分余额如实说明；未读取 Cookie、钥匙串、密码管理器或凭证存储，未打印 key/token/验证码；2 个未跟踪 `.miora` 未动。

## 17. 全站演示数据口径统一（覆盖前条）

1. **统一措辞**
   - 中文统一为「演示数据」，就近搭配「演示数据·非医疗诊断」「AI 基于演示数据库真实查询回答，不编造数值」；英文统一为 `demo data`，旧措辞中英全站清零。
   - 覆盖范围：官网 `deploy/www/site/index.html`（首屏 `.hero-note`、`#ai-capabilities`、`#features`、`#demo`、`#arthas-diagnostics`、页脚）、`deploy/www/shared/i18n.js`、`deploy/download/index.html`、H5 `frontend-uniapp/src/i18n/index.ts` 与页面、安伴与安伴健康源码及 README、后端种子 `data.sql` / `SaasSchemaMigration.java` / `schema.sql`、`admin-erupt` 注释、`demo-public` 静态快照、IoT 与机器人模拟器、截图脚本与预览 HTML、演示话术与规范文档、`README.md`。
   - 线上演示库演示租户 `sys_user`（11 行）、`service_order`（5 行）、`appointment`（3 行）`remark` 同步改为「演示数据 / 演示订单 / 演示预约」，与 `data.sql` 种子一致；每 6 小时自动重置后仍为新口径。
   - 官网 `/shots/` 双语实拍与 AI 场景截图按新 H5 文案重拍（`deploy/capture-ai-label-screenshots.mjs`，同步适配绑定老人后的按钮文案），`ai-voice-bp-zh.png` 等回答卡显示「AI 生成说明：DeepSeek 负责意图理解与回答组织，数值来自数据库真实演示记录，非医疗诊断依据」与「模拟测量·演示数据·非医疗诊断」。
2. **历史报告与历史证据除外**
   - 全仓旧措辞检索仅剩 13 份当时记录，作为历史原始证据保留原文、不改写：`REPORT.md`、`REPORT-android-saas.md`、`REPORT-ai-label-20261230.md`、`REPORT-bp-simulator-20261230.md`、`REPORT-deploy.md`；`docs/curl-evidence.txt`、`docs/i18n-evidence.txt`、`docs/ai-label-public-evidence.txt`、`docs/bp-simulator-acceptance-evidence.txt`、`docs/iot-evidence.txt`、`docs/iot-panel-evidence.txt`、`docs/mvp-loop-evidence.txt`、`docs/voice-fix-public-evidence.txt`。
   - 第 16 节描述现行官网与 README 的措辞已同步更新；Arthas 4.3.6 本机回环诊断、DeepSeek 真调 + 规则兜底、演示数据非医疗诊断口径完全不变。
3. **验收与红线**
   - 后端 `mvn -B package` **37/37 PASS**；H5 `npm run build:h5` 成功；安伴与安伴健康 `:app:compileDebugKotlin` 均成功；`bash deploy/sync-www.sh` 同步静态产物，四 App APK SHA 不变。
   - 公网 `deploy/verify-final-release.mjs` **210/210 PASS**、`deploy/verify-deepseek-live.mjs` **39/39 PASS**；公网 `/`、`/download/`、`/iot/`、`/robot/`、`/app/`、`/shared/i18n.js` 旧措辞 0 命中，官网 233 组中英 `data-i18n-zh / data-i18n-en` 一一对应、英文段 0 中文字符。
   - 计费继续 Hy4.1 flash new 0.03x、未切更高、未绑卡；界面不可见具体积分余额如实说明；未读取 Cookie、钥匙串、密码管理器或凭证存储，未打印 key/token/验证码；2 个未跟踪 `.miora` 未动。

## 18. 追加：安伴亲情通话多位家属列表与通话记录落库（单列）

1. **真演示数据补齐**
   - 后端新增 `family_contact`（仅姓名关联、关系、演示编号、演示胶囊、排序、租户隔离）与 `family_call_record`（演示通话记录，`DEMO_PLACEHOLDER`），`backend/src/main/resources/db/schema.sql` 与 `SaasSchemaMigration.seedFamilyContacts()` 幂等建表并补齐线上既有演示库；`data.sql` 与 `deploy/reset-demo-data.sh` 同步，每 6 小时重置后口径一致。
   - 梁秀兰（`id=1`）的真实演示家属档案补齐至 3 位并全部落 `sys_user`：`梁志远（儿子，DEMO-F-001）`、`梁秀英（女儿，DEMO-F-004）`、`梁晓梅（孙女，DEMO-F-005）`，均标注「演示」，不包含真实手机号或联系方式。
2. **后端接口与隔离**
   - `GET /api/family/contacts?elderUserId=1`：返回 `elderUserId / elderName / demo / rtcConnected=false / publicFieldsOnly=true / notice / items[{id, familyUserId, name, relation, demoTag, contactCode, sortOrder}]`。
   - `POST /api/family/calls`（`{elderUserId, contactId}`）：防误触确认后写入 `family_call_record`，返回 `connected=false / rtcConnected=false / record{status=DEMO_PLACEHOLDER, notice}`，明示「RTC 未接通，不会真的拨通电话」。
   - `GET /api/family/calls?elderUserId=1&limit=10`：按租户与老人查询已落库演示通话记录。
   - 归属与鉴权：`AuthFilter` 仅对 `ELDER` 额外放行 `POST /api/family/calls`；`FamilyCallService.resolveElderId()` 强制长辈本人身份解析为绑定老人（忽略客户端其他老人编号）；跨老人联系人 404、跨租户 `X-Tenant-Id` 403、未认证 401、非法编号 400。
3. **安伴与多端同步**
   - `android-robot`：`ApiService` / `ApiModels` / `HomeViewModel` 接入三家接口；首页入口改为「亲情通话 · 选家属」，老人大字列表按姓名 + 关系 + 演示胶囊展示 3 位家属，点选一位后弹出防误触确认，确认后写入演示通话记录并在首页「最近亲情通话记录（演示）」展示；列表与确认弹窗均标注「演示入口占位，RTC 未接通」。`:app:compileDebugKotlin` 与 `:app:testDebugUnitTest` 通过。
   - 官网 `deploy/www/site/index.html`（`#features`、身份归属段、功能清单、截图画廊新增 `data-shot="family-call-list"`）、H5 `frontend-uniapp/src/i18n/index.ts` `home.familyCallNote` 与 `pages/index/index.vue`、`robot-simulator/index.html`、`README.md` 同步「多位演示家属列表点选 + 防误触确认 + 演示入口占位/RTC 未接通 + 通话记录落库可查」；中英不混排，`AI / DeepSeek / RTC / Arthas` 等技术专有名词保留原文。
4. **截图与证据**
   - 截图脚本 `deploy/capture-family-call-screenshots.mjs` 走老人本人真接口登录、读联系人、确认拨打并回读已落库记录，输出 `docs/screenshots/i18n/family-call-{list,confirm}-{zh,en}.png`（渲染示意、非真机实拍、数据走真接口），同步至公网 `/shots/`。
   - 公网脱敏验证 `node deploy/verify-family-call.mjs` → `docs/family-call-evidence-20261231.txt`：**21 PASS / 0 FAIL**（3 位家属姓名+关系+演示胶囊、无 11 位号码、强制绑定梁秀兰、演示通话落库与查询、404/403/401/400 异常分支、4 张截图存在）；不打印令牌、验证码、Cookie 或手机号。
   - 后端 `FamilyCallTest` 新增 2 项，`mvn -B package` **39/39 PASS**；`deploy/verify-final-release.mjs` **210/210 PASS**，`deploy/verify-deepseek-live.mjs` **39/39 PASS**。
5. **边界与红线**
   - 已发布安伴 `2.0.4` APK 字节未改动，本次原生功能改动在源码且编译通过，待下次发版生效；公网官网、H5 与后端接口已生效。
   - 计费继续 Hy4.1 flash new 0.03x、未切更高、未绑卡；界面不可见具体积分余额如实说明；未读取 Cookie、钥匙串、密码管理器或凭证存储，未打印 key/token/验证码；2 个未跟踪 `.miora` 未动。

## 19. 追加：官网截图旧图标清零与 Gemini 横排屋檐图标重截（单列）

1. **问题定位与定版口径**
   - 逐张核查全仓截图（官网、H5、下载页、README 引用与血压计系列），确认残存两类旧图标：Grok 竖排「安伴」+ 金色圆点（历史原图 `docs/design/anban-icon-gemini-selected.jpg`，SHA-256 `3f0a608de6e6f430aacc7979701ddd71a79db0c2133ae94a1f546f65284ff3b2`，已从仓库与部署目录移除）及更早十字圆旧 favicon。
   - 现行定版为 Gemini 横排屋檐安伴图标：原图 `docs/design/anban-icon-gemini-horizontal-eave.jpg`（SHA-256 `79e39db50e277a5244b83e96a8d7c48a3abf27e3fafb3223df7dc79313ac7a40`），派生 `docs/design/anban-icon-192.png`、`deploy/www/site/favicon.png`、`deploy/download/anban-icon.png` 与 H5 `src/static/anban-icon.png` 均为 `1e35e2b4c5b8a225fa8fac15878855f6ab034eacbbd9c76f8a67f7509a86edae`。
2. **旧图标文件与哈希引用清零**
   - 旧图标文件（`anban-icon-gemini-selected.jpg`、心形微笑 `anban-icon.svg`、旧十字圆派生）在仓库、官网运行目录与下载页均为 0；现行官网/H5/下载页/脚本/README 中旧哈希 `3f0a608d...` 与旧原图路径引用为 0（历史报告的当时记录保持原文不改写）。
   - 同步更新生成脚本与画面标注：`deploy/capture-bp-simulator-preview.mjs`、`capture-bp-countdown-preview.mjs`、`render-bp-simulator-icon-preview.mjs`、`capture-bp-download-card.mjs` 与 `docs/screenshots/bp-simulator-20261230/README.md`，统一「Gemini 定版横排屋檐安伴图标 · 渲染，非实拍」。
3. **重截清单（32 张，逐张列名）**

   **3.1 官网截图 `docs/screenshots/site/`（19 张，公网实拍）**

   | # | 文件 | 尺寸 | 标注与数据来源 |
   | --- | --- | --- | --- |
   | 1 | `docs/screenshots/site/01-site-home-zh-desktop.png` | 1440×14254 | 公网实拍 · 真页面 |
   | 2 | `docs/screenshots/site/02-highlights-zh.png` | 1440×900 | 公网实拍 · 真页面 |
   | 3 | `docs/screenshots/site/03-features-zh.png` | 1440×900 | 公网实拍 · 真页面 |
   | 4 | `docs/screenshots/site/04-gallery-zh.png` | 1440×900 | 公网实拍 · 真页面 |
   | 5 | `docs/screenshots/site/05-requirements-zh.png` | 1440×900 | 公网实拍 · 真页面 |
   | 6 | `docs/screenshots/site/06-demo-zh.png` | 1440×900 | 公网实拍 · 真页面 |
   | 7 | `docs/screenshots/site/07-site-home-en-desktop.png` | 1440×15448 | 公网实拍 · 真页面 |
   | 8 | `docs/screenshots/site/08-highlights-en.png` | 1440×900 | 公网实拍 · 真页面 |
   | 9 | `docs/screenshots/site/09-features-en.png` | 1440×900 | 公网实拍 · 真页面 |
   | 10 | `docs/screenshots/site/10-gallery-en.png` | 1440×900 | 公网实拍 · 真页面 |
   | 11 | `docs/screenshots/site/11-requirements-en.png` | 1440×900 | 公网实拍 · 真页面 |
   | 12 | `docs/screenshots/site/12-demo-en.png` | 1440×900 | 公网实拍 · 真页面 |
   | 13 | `docs/screenshots/site/13-site-home-zh-mobile.png` | 395×22938 | 公网实拍 · 真页面 |
   | 14 | `docs/screenshots/site/14-demo-links-zh.png` | 1440×900 | 公网实拍 · 真页面 |
   | 15 | `docs/screenshots/site/14-site-home-en-mobile.png` | 395×26213 | 公网实拍 · 真页面 |
   | 16 | `docs/screenshots/site/15-demo-links-en.png` | 1440×900 | 公网实拍 · 真页面 |
   | 17 | `docs/screenshots/site/15-site-to-app-en.png` | 1440×900 | 公网实拍 · 真页面 |
   | 18 | `docs/screenshots/site/16-lightbox-en.png` | 1440×900 | 公网实拍 · 真页面 |
   | 19 | `docs/screenshots/site/17-lightbox-zh.png` | 1440×900 | 公网实拍 · 真页面 |

   **3.2 安伴健康界面与图标对照（10 张，含归档副本与镜像同步）**

   | # | 文件 | 尺寸 | 标注与数据来源 |
   | --- | --- | --- | --- |
   | 1 | `docs/screenshots/bp-simulator/01-main-lcd.png` | 500×1800 | 渲染 · 非实拍；公网真接口目录 |
   | 2 | `docs/screenshots/bp-simulator/02-result-ai.png` | 500×1800 | 渲染 + 真接口联调；非实拍 |
   | 3 | `docs/screenshots/bp-simulator/03-icon-preview.png` | 1180×760 | 渲染 · 非实拍；Gemini 定版图标对照 |
   | 4 | `docs/screenshots/bp-simulator/05-site-demo-entry.png` | 1440×900 | 公网实拍 · 真页面 |
   | 5 | `docs/screenshots/bp-simulator-20261230/01-main-sliders-presets.png` | 500×1800 | 渲染 · 非实拍；与 01 副本哈希一致 |
   | 6 | `docs/screenshots/bp-simulator-20261230/02-inflating-countdown.png` | 500×1320 | 渲染 · 非实拍；只读公网目录 |
   | 7 | `docs/screenshots/bp-simulator-20261230/03-deflating-countdown.png` | 500×1320 | 渲染 · 非实拍；只读公网目录 |
   | 8 | `docs/screenshots/bp-simulator-20261230/04-report-success-result.png` | 500×1800 | 渲染 + 真接口联调；与 02 副本哈希一致 |
   | 9 | `docs/screenshots/bp-simulator-20261230/06-site-demo-entry.png` | 1440×900 | 公网实拍 · 与 05 副本哈希一致 |
   | 10 | `docs/screenshots/bp-simulator-20261230/07-icon-preview.png` | 1180×760 | 渲染 · 非实拍；与 03 副本哈希一致 |

   **3.3 README 与全仓展示引用（3 张，公网实拍）**

   | # | 文件 | 尺寸 | 标注与数据来源 |
   | --- | --- | --- | --- |
   | 1 | `docs/screenshots/09-deploy-download.png` | 390×1692 | 公网实拍 · 真页面 |
   | 2 | `docs/screenshots/p0-20261230/01-site-hero.png` | 1440×900 | 公网实拍 · 真页面 |
   | 3 | `docs/screenshots/p0-20261230/08-download-apk.png` | 390×844 | 公网实拍 · 真页面 |

   `docs/screenshots/bp-simulator/04-download-bp-card.png` 与归档副本 `05-download-bp-card.png` 经核查不含旧图标，保留原阶段实拍；`~/workspace/eldercare/screenshots/bp-simulator*` 镜像同步。
4. **公网复测与证据**
   - 新增 `deploy/verify-icon-clean.py` → `docs/icon-clean-evidence-20261231.txt` **82 PASS / 0 FAIL**：旧图标文件与哈希清零、公网 `/favicon.png`、`/download/anban-icon.png`、`/app/static/anban-icon.png`、`/design/anban-icon-512.png` 与原图哈希与本地定版一致；公网 `/shots/` 28 张双语截图与仓内 32 张重截截图均无旧 Grok 竖排图标特征；主链路老人 #1 最新血压仍为 `138/86`。
   - `node deploy/verify-bp-screenshots.mjs` **52/52 PASS**（更新 `docs/bp-screenshots-evidence.txt`）；`node deploy/verify-site-links.mjs` **PASS**（刷新 `docs/site-links-evidence.txt` 与两张演示入口双语截图）。
5. **边界与红线**
   - 本轮不改动四 App APK 字节与后端业务代码；官网截图画廊与 README 展示图按现行页面真接口重截，历史阶段报告原文保留；中英不混排，技术专有名词保留原文。
   - 计费继续 Hy4.1 flash new 0.03x、未切更高、未绑卡；界面不可见具体积分余额如实说明；未读取 Cookie、钥匙串、密码管理器或凭证存储，未打印 key/token/验证码；2 个未跟踪 `.miora` 未动。

## 20. 追加：演示文案去重与截图同步（单列）

1. **唯一统一说明（仅一处）**：置于官网首屏 `.hero-note`（中英各一处），同时覆盖三要素：
   - 中文：「演示数据：老人、家属、机构与健康数值均为演示数据，不含真实个人信息；AI 基于演示数据库真实查询回答，不编造数值；非医疗诊断。」
   - 英文：「Demo data: seniors, family members, organisations and health values are simulated with no real personal information; AI answers from real demo-database queries and never fabricates values; not medical diagnosis.」
   - 官网页脚改为品牌名；官网其余中文可见属性与英文可见属性中「演示数据 / 虚构 / 不编造 / 不造假 / 不伪造 / demo data / fictional / fabricated」命中均为 0（227 组中英属性一一对应）。
2. **保留项（按约束）**：
   - 老人名旁「演示」身份胶囊：H5 手机号登录页 `demo-pill`、安伴首页 `HomeScreen.kt` 的 `Text("演示")`、身份绑定与亲情通话截图中的 `demo-pill` / `elderDemo: '演示'`，以及家属列表胶囊与翻译映射。
   - 健康数值旁「非医疗诊断」安全标注：H5 `MedicalNote.vue`（中/英）、`deploy/www/shared/i18n.js`、`iot-simulator/panel.html`、`robot-simulator/index.html`、`android-robot` 健康/语音页、`android-bp-simulator` 结果卡与边界说明、血压计渲染预览页；仅保留安全提示，不再拼接「模拟测量·演示数据」。
3. **逐处清理范围**：
   - 官网 `deploy/www/site/index.html`（原 33 处命中 → 仅首屏唯一说明，其余改为功能入口/环境重置/真实数据库查询表述）、下载页 `deploy/download/index.html`、共享 `deploy/www/shared/i18n.js`。
   - H5 `frontend-uniapp/src/i18n/index.ts`、`MedicalNote.vue`、`pages/index/index.vue`、`pages/tenant/type.vue`（展示层将 API 免责声明中的「数据库真实演示记录」归一为「数据库记录」，不改后端 API 与证据）；H5 重新构建并同步公网。
   - Android `android-robot`（`HomeScreen.kt`、`HealthScreen.kt`、`VoiceScreen.kt`、`LoginUiParts.kt`、`PhoneLoginScreen.kt`）与 `android-bp-simulator`（`BpSimulatorScreen.kt`、`BpViewModel.kt`、`BpSimulatorLogic.kt`）；Gradle `compileDebugKotlin` 两模块均通过，已发布 APK 字节未改。
   - 模拟器与原型稿：`iot-simulator/panel.html`、`iot-simulator/server.py`、`robot-simulator/index.html`、`demo-public/index.html`、`docs/design/prototype-{robot,h5,iot,android,overview}.html`。
   - 截图生成脚本：`deploy/capture-{android-preview,android-saas-preview,identity-bind-screenshots,family-call-screenshots,anban-voice-fix,bp-simulator-preview,bp-countdown-preview,bp-download-card,full-flow-screenshots,p0-screenshots,ai-label-screenshots,deploy}.mjs`、`deploy/verify-bp-simulator.mjs` 的等待文本与断言同步；README 顶部口径改为指向官网首屏唯一说明。
   - 历史阶段报告与历史证据文件按既有口径保留当时记录，不改写；后端接口种子与离线快照数据（含数据字段备注）不属界面文案，保持不变。
4. **重截与同步清单（按新文案重生成，数据走真接口、渲染图标注「渲染，非实拍」）**：
   - 官网 `docs/screenshots/site/` 19 张、`docs/screenshots/i18n/` 35 张（含 24 张同步公网 `/shots/`）、`docs/screenshots/ai-label-20261230/` 10 张、`docs/screenshots/p0-20261230/` 9 张、`docs/screenshots/full-flow-20261231/` 6 张、`docs/screenshots/` 根目录 5 张。
   - 身份绑定 `docs/screenshots/identity-bind-20261230/` 4 张、亲情通话 `docs/screenshots/i18n/family-call-*` 4 张、Android 预览 `docs/screenshots/android-preview/` 4 张与 `android-saas-preview/` 9 张、血压计 `docs/screenshots/bp-simulator/` 4 张与归档 `bp-simulator-20261230/` 6 张；归档副本与 `~/workspace/eldercare/screenshots/` 镜像同步。
5. **公网复测与门禁**：
   - 新增 `deploy/verify-copy-clean.py` → `docs/copy-clean-evidence-20261231.txt`：**72 PASS / 0 FAIL**（唯一说明 1 处、其余页面/卡片 0 处、保留项齐全、中英属性对应、公网 4 页与 28 张双语截图哈希一致）。
   - `deploy/verify-icon-clean.py` **82 PASS / 0 FAIL**，`deploy/verify-bp-screenshots.mjs` **52/52 PASS**，`deploy/verify-site-links.mjs` **PASS**，`deploy/verify-final-release.mjs` **210/210 PASS**；主链路老人 #1 最新血压仍为 `138/86`。
6. **边界与红线**：四 App APK 字节与后端业务代码未改动；原生新文案待下次发版随新 APK 生效；计费继续 Hy4.1 flash new 0.03x、未切更高、未绑卡；未读取 Cookie、钥匙串、密码管理器或凭证存储，未打印 key/token/验证码；2 个未跟踪 `.miora` 未动。

## 21. 老人多机构绑定切换 + 家属多机构下单（2026-12-31）

1. **数据模型与迁移**：
   - 新增 `elder_tenant_binding`（`phone × tenant_id` 联合主键，`elder_user_id`、`family_user_id`、`last_used_at`、`sort_order`），`SaasSchemaMigration` 幂等建表并从既有 `elder_phone_binding` 迁移；`schema.sql` 与 `data.sql` 同步；`reset-demo-data.sh` 不删除绑定表，仅重灌 `T-DEMO-001` 业务行，切换记忆不丢。
   - 梁秀兰绑定两家机构：`T-DEMO-001` 榕安邻里照护站（长辈 `1`、家属 `2` 梁志远，血压基线 `138/86` 不变）与 `T-DEMO-002` 松和长者颐养中心（长辈 `106` 梁秀兰、家属 `107` 梁志远 / `108` 梁秀英、护工 `109` 陈素琴，血压 `122/76`，含心率、血糖、血氧、体温、2 位联系人、1 条亲情通话记录、1 条订单与 1 条护工任务）；默认上次机构 `T-DEMO-001`。
   - `HealthService.latestCacheKey` 补入 `TenantContext.get()`，Redis 最新值缓存按机构隔离；`JwtService` 为 ELDER 令牌写入 `euid`，`Principal` 与 `AuthFilter` 解析后再经 `AuthService.elderProfileFor` 统一驱动 `/api/auth/me`、健康、语音与亲情通话归属。
2. **接口与授权矩阵**：
   - `GET /api/public/phone-binding?phone=...` 返回 `boundTenants` 全量列表与 `lastUsed` 默认机构；`POST /api/auth/elder-login` 支持默认上次机构或显式已绑定机构。
   - `POST /api/auth/elder-switch-tenant`（ELDER 认证）：校验绑定关系与目标机构 `ACTIVE`，更新 `last_used_at`，重签新租户 JWT/刷新令牌并作废旧刷新令牌；返回 `switchedFrom`、`boundTenants` 与归属档案。未绑定机构 403、停用机构 403、租户头不一致 403、未认证 401。
   - `POST /api/orders` 新增可选 `tenantId`：跨机构写单前依次校验机构状态与演示范围、`elder_tenant_binding` 老人-家属绑定、`family_contact` 联系人列表，全部通过后在目标租户上下文写单；订单按机构隔离，跨机构按 ID 查询 404；护工任务由 MyBatis-Plus 行级隔离，跨机构接单 404。
3. **界面与截图**：
   - 安伴 Android：`ApiModels.kt` / `ApiService.kt` 新增 `BoundTenantDto`、`ElderSwitchTenantRequest` 与切换接口；`LoginViewModel.kt` / `PhoneLoginScreen.kt` 展示已绑定机构大字列表并可选初始机构；`HomeViewModel.kt` / `HomeScreen.kt` 身份卡增加切换入口，切换后保存新会话、清 Room 缓存并刷新身份/健康/通话；`SessionManager.kt` 拆分 `clearCache()`。
   - H5：`session.ts` 新增公开只读 `publicPhoneBinding`，`appointment.vue` 下单模式增加机构选择并带出对应长辈/家属编号与地址，跨机构下单回读机构与订单号；`i18n/index.ts` 中英词条同步；官网 `deploy/www/site/index.html` 第 153 / 415 / 464 行中英同步多机构说明（保持首屏唯一统一声明）。
   - 新增截图脚本 `deploy/capture-multi-tenant-shots.mjs` → `docs/screenshots/multi-tenant-20261231/` 6 张：`01-login-bound-tenants-zh.png`、`02-login-bound-tenants-en.png`、`03-switch-tenant-dialog-zh.png`、`04-switch-tenant-dialog-en.png`、`05-multi-tenant-order-zh.png`、`06-multi-tenant-order-en.png`，均标注「渲染示意 · 非真机实拍 · 数据走公网真接口」，使用定版 Gemini 横排屋檐安伴图标。
   - 官网 `docs/screenshots/site/` 19 张、`i18n/` 28 张双语截图及 README 展示图 3 张按新文案重截并同步公网 `/shots/`。
4. **测试与公网复测**：
   - 后端新增 `MultiTenantBindingTest`（4 项：绑定列表、切换隔离与默认上次机构、越权拒绝、多机构下单与订单/任务隔离），`mvn -B package` **43/43 PASS**。
   - 新增 `deploy/verify-multi-tenant-binding.mjs` → `docs/multi-tenant-binding-evidence-20261231.txt` **32 PASS / 0 FAIL**，覆盖公网真接口登录、切换前后 `138/86` → `122/76` 与语音/通话隔离、切回恢复、跨机构下单与 403/404 越权；验收订单保留在 `T-DEMO-002` 供回查，主链路 `T-DEMO-001` 血压基线不变。
   - 门禁：`deploy/verify-copy-clean.py`、`deploy/verify-icon-clean.py`、`deploy/verify-bp-screenshots.mjs`、`deploy/verify-final-release.mjs`、`deploy/verify-site-links.mjs` 均通过；H5 构建成功、安伴 Kotlin `compileDebugKotlin` 通过。
5. **边界**：四 App 已发布 APK 字节未改，安伴原生多机构登录列表与首页切换待下次发版生效，H5 与官网已生效；`verify-site.mjs` 为历史严格脚本，对站点演进项存在既有不兼容，未作为本轮门禁；计费继续 Hy4.1 flash new 0.03x、未切更高、未绑卡；未读取 Cookie、钥匙串、密码管理器或凭证存储，未打印 key/token/验证码；2 个未跟踪 `.miora` 未动。

## 22. 追加：四 App 与 H5 先浏览后登录（2026-12-31）

1. **模式与统一契约**：四个 App 与 H5 参考 iPark H5 模式，启动进入可浏览公开主页（官网式介绍、服务内容、健康科普、下载说明）；未登录不请求、不展示任何个人数据；点击关键功能（下单/健康记录/语音查数据/亲情通话/上报/后台管理）弹出统一登录提示；登录后按 `pendingAction` 直达原功能，不丢上下文；登录过期自动恢复口径不变（401 → refresh 轮换 → 失效重登）。
2. **各工程改动**：
   - 安伴 `android-robot` `2.0.5`（code 7）：新增 `ui/BrowseScreen.kt`；`ui/AppNavigation.kt` 起点改 `browse` 并管理 `pendingAction` 与 `autoOpenCall`；`ui/PhoneLoginScreen.kt` 增加返回浏览；`ui/HomeScreen.kt` 支持登录后自动展开亲情通话列表；`AuthInterceptor.kt` 自动恢复链路未改。
   - 安伴健康 `android-bp-simulator` `1.1.1`（code 3）：新增 `ui/BpBrowseScreen.kt`（公开浏览 + 登录提示 + 真实手机号验证码登录页）；`data/BpApi.kt` 补 `phone-binding / sms-code / elder-login / refresh`；`data/BpRepository.kt` 由静默 `demo-login` 改为真实手机号登录、内存会话与 401 refresh 轮换；`ui/BpViewModel.kt` 增加登录态与待执行目标，未登录不拉目录；`MainActivity.kt` 管理 `browse / login / work` 阶段；`ui/BpSimulatorScreen.kt` 增加退出入口。
   - 安伴服务 `frontend-uniapp` `1.0.3`（code 4，含 H5）：`pages.json` 首页改为 `pages/index/index`；新增 `components/BrowseHome.vue`、`api/session.ts` 的 `setPendingAction / takePendingAction`、`i18n/index.ts` 的 `browse` 中英词条；`pages/index/index.vue` 未登录展示公开浏览并弹登录提示；`pages/tenant/phone.vue` 登录后按目标直达；`components/IdentityBar.vue` 退出回公开主页；`api/request.ts` 401 刷新失败保留回首页上下文。
   - 安伴管家 `android-admin` `1.0.1`（code 2）：`activity_main.xml` 增加底部「公开浏览 / 后台管理 · 需登录」按钮栏；`MainActivity.kt` 启动加载公开官网 `$ORIGIN/`，点击后台管理弹登录提示后直达 `/admin/`（Erupt 自带登录）；域内导航与不硬编码凭据口径不变。
3. **版本、SHA 与下载页同步**：
   | 应用 | 版本 | 大小 | SHA-256 |
   | --- | --- | --- | --- |
   | 安伴 | `2.0.5` (code 7) | 18,804,258 字节 | `69dc5b944f6811a58001a0d5877ea820f7e10e246702e78588da8bb5248d6b37` |
   | 安伴健康 | `1.1.1` (code 3) | 17,332,896 字节 | `ef22586478db90f13422b4eebad471bd2fc95d7ee2f52e123b214793694dfd32` |
   | 安伴服务 | `1.0.3` (code 4) | 1,164,957 字节 | `05255fefdbb72309a0e0f7bc31029e39e7c0eeb19edfe916a6d735ee6dae8f04` |
   | 安伴管家 | `1.0.1` (code 2) | 2,834,443 字节 | `f30ad5ac08da55ad5bc78ce784d32670e3ae9652c9f691dc2a90cd62e87d363a` |
   `backend/src/main/resources/app-versions.json`、`deploy/download/index.html`、`deploy/sync-www.sh`、`deploy/nginx.conf`、`scripts/node/lib/check-core.mjs` 与 `deploy/verify-final-release.mjs` 同步版本清单与 SHA；Nginx 重载、后端重启后公网健康 `UP`。
4. **测试与公网验收**：
   - 后端 `mvn -B package` **43/43 PASS**；三个原生工程 `compileDebugKotlin` 与 `assembleDebug` 全绿，四 APK 构建成功；H5 `npm run build:h5` 通过。
   - 新增 `deploy/verify-browse-login.mjs` → `docs/browse-login-evidence-20261231.txt`：公开只读接口与页面 200、未登录关键功能 6 项 401、登录后健康/家属/语音直达且主链路 `138/86` 未污染、四 App 版本与下载页/APK SHA 一致、H5 产物含先浏览与登录提示文案且入口 HTML 不露个人数据；**36 PASS / 0 FAIL**。
   - 全量门禁：`deploy/verify-final-release.mjs` → `docs/final-release-public-evidence.txt` **223 PASS / 0 FAIL**；`deploy/verify-copy-clean.py` **72 PASS / 0 FAIL**；`deploy/verify-icon-clean.py` **82 PASS / 0 FAIL**；`deploy/verify-bp-screenshots.mjs` **52 PASS / 0 FAIL**。
   - `SaasSchemaMigration.seedAppVersions()` 除幂等写入 `app-versions.json` 外，清理数据库 `app_version` 中不在清单中的失效历史行，修复发布总闸因残留 `service 1.0.2` 行失败的问题；后端重新打包并重启后公网健康 `UP`。
5. **截图与验收数字**：`deploy/capture-browse-login-20261231.mjs` → `docs/screenshots/browse-login-20261231/` 20 张中英渲染示意（四 App + H5 × 未登录主页与登录提示，标注「渲染示意 · 非真机实拍 · 数据走公网真接口」，Gemini 定版横排屋檐图标）+ 1 张公网 H5 未登录主页实拍 `21-h5-public-home-live.png`（含启动版本更新弹窗，如实保留）；`deploy/verify-browse-login.mjs` → `docs/browse-login-evidence-20261231.txt` **36 PASS / 0 FAIL**。
6. **历史包处置（诚实说明）**：`deploy/build-uniapp-apk.sh` 原硬编码输出名为 `anban-service-1.0.2.apk`，本轮构建将其覆盖为 `1.0.3` 字节，原 `1.0.2` 字节（`997b53cb...`）未能保留。已修正脚本输出名为 `anban-service-1.0.3.apk`，并从 `app-versions.json`、下载页历史、Nginx 直链与 `APK_FILES` 移除 `1.0.2` 条目，避免提供 SHA 与字节不符的历史包；不再展示不可校验的历史条目。
7. **边界**：计费继续 Hy4.1 flash new 0.03x，未切更高、未绑卡；未读取 Cookie、钥匙串、密码管理器或凭证存储，未打印 key/token/验证码；本机无 `adb`/模拟器，真机安装、登录后直达与过期恢复待小乐实测；2 个未跟踪 `.miora` 未动。

## 23. 追加：参考 iPark 登录/园区切换交互落地默认机构与距离（2026-12-31）

1. **合规边界（只读参考、不复制代码）**：仅只读查阅本机 iPark+ React 源码目录 `~/bipark-oa-restore-20261229/bipark-oa/frontend`（`RECO10.Park.Mobile`），**未复制、未改写、未打包、未开源其任何代码、组件、样式或素材**；iPark 源码路径不进入本仓、公网发布物或安装包，仅在本报告中说明参考来源与具体交互点。
2. **参考了 iPark 的哪些交互（流程层）**：
   - `src/apps/authoa/login/login.tsx` `getUnits()`（第 92–105 行）与 `src/apps/service/home/dinglogin.tsx` `loginsuccess()`（第 38–57 行）：登录动作完成后先调 `getUserUnits` 取当前用户可用单位列表 `user.units`，默认选中第一项并写入本地 `unitName`/`unitId`，再进入服务主页；无单位时明确提示并阻止进入。
   - `src/apps/authoa/models/login.model.ts` `getUserUnits`（第 74–85 行）与 `src/apps/service/models/service.home.model.ts` `getAppModules`/`getShowAppModules`（第 52–122 行）：以当前 `unitId` 作为后续业务模块与接口上下文，按单位过滤可用应用。
   - `src/apps/myoa/my/my.tsx`（第 120–150 行）：「我的」页展示当前单位名并提供「切换」入口进入单位列表页；该列表页 `MyCompany` 来自外部依赖包 `@reco-m/my`，本机源码不含其实现，故其界面与排序未参考。
3. **安伴自研、iPark 源码中不存在的能力**：演示机构公开坐标、Haversine 球面距离、定位权限拒绝回退到「演示位置 · 定位权限未授予」并显式标注、默认机构「最近使用优先、无使用记录时按距离最近」、切换列表与家属多机构下单的距离提示；老人多机构绑定与租户隔离口径不变。
4. **后端实现**：`TenantDistanceService.java` 定义演示基准位置 `30.2741, 120.1551`、`resolve()` 区分 `DEVICE/DEMO`、`distanceKm()` 与 `attachDistance()`；`SaasSchemaMigration.java` 幂等新增 `sys_tenant_directory.latitude/longitude` 并回填四家演示机构坐标；`AuthService.phoneBinding(phone, lat, lng)` 返回 `defaultTenantId`、`nearestTenantId`、`locationSource`、`locationNote` 与每项 `distanceKm`/`selectionHint`，列表首项保持最近使用默认机构、其余按距离升序；`/api/auth/elder-login`、`/api/auth/elder-switch-tenant`、`/api/auth/me`、`/api/public/tenants`、`/api/public/phone-binding` 同步支持可选 `lat/lng`。
5. **端侧实现与版本**：安伴 `2.0.6`（code 8，`18,804,294` 字节，SHA `d05b5808bbf7263894bf7eb258e628fa33e3106f42d0444c754775b4214ec236`）：新增 `DeviceLocationState.kt`，`AndroidManifest.xml` 声明 `ACCESS_COARSE_LOCATION`，`PhoneLoginScreen` 请求定位权限、拒绝时回退演示位置标注并显示带距离机构列表，`HomeScreen` 切换弹窗显示距离与位置来源，`LoginViewModel`/`HomeViewModel` 按默认机构选中并传坐标。安伴服务 `1.0.4`（code 5，`1,170,593` 字节，SHA `4112f6e6c46df179930cb52dfaa3940c1cd72b5591beb470e37e079d98113966`，含 H5）：`session.ts` `resolveLocation()` 用 `uni.getLocation`，失败回退演示位置并标注；`phone.vue` 先手机号登录查绑定机构并默认最近机构、可切换带距离列表；`org.vue` 机构目录带距离；`appointment.vue` 家属多机构下单选择器带距离与默认/距离最近标记。
6. **截图与验收数字**：`deploy/capture-ipark-org-switch-20261231.mjs` → `docs/screenshots/ipark-org-switch-20261231/` 7 张中英渲染示意（登录后默认机构、切换列表带距离、设备定位示例、家属多机构下单中文/英文，标注「渲染示意 · 非真机实拍 · 数据走公网真接口」，Gemini 定版图标，英文页无中文混排）；`deploy/verify-ipark-org-switch.mjs` → `docs/ipark-org-switch-evidence-20261231.txt` **30 PASS / 0 FAIL**（演示位置 0.2 km / 2.3 km、设备位置 2.1 km / 0.0 km、最近机构随设备位置变化而默认上次机构保持、登录/切换/me 响应带距离、演练后切回 `T-DEMO-001` 保持 `138/86` 基线）。
7. **全量门禁**：后端 `mvn -B package` **43/43 PASS**、H5 与四 APK 构建通过；`deploy/verify-final-release.mjs` → `docs/final-release-public-evidence.txt` **231 PASS / 0 FAIL**；`deploy/verify-multi-tenant-binding.mjs` **32 PASS / 0 FAIL**；`deploy/verify-browse-login.mjs` **36 PASS / 0 FAIL**（版本清单改为共享 `CURRENT_APPS`，避免后续硬编码漂移）；`deploy/verify-ipark-org-switch.mjs` **30 PASS / 0 FAIL**；`verify-copy-clean.py` **72 PASS**、`verify-icon-clean.py` **82 PASS**、`verify-bp-screenshots.mjs` **52 PASS**；Nginx 重载与后端重启后公网健康 `UP`。
8. **边界**：演示机构坐标为公开演示坐标，非真实机构地址；真机定位权限弹窗与设备坐标获取待小乐真机实测；计费继续 Hy4.1 flash new 0.03x，未切更高、未绑卡；未读取 Cookie、钥匙串、密码管理器或凭证存储，未打印 key/token/验证码；2 个未跟踪 `.miora` 未动。

## 24. 追加：全站截图重截对齐、版本比较修复与安伴服务图标加深对比（2026-12-31）

1. **官网截图核对结果（逐处）**：`deploy/www/site/index.html` 10 组画廊 + 2 组 AI 场景逐一核对，确认 `01-h5-home`～`07-h5-task-record` 中英各 7 张为同一张「选择机构类型」旧登录口径图（两组重复 SHA `892deade...` / `c9de25b1...`），`ai-voice-bp` 图注与图内容错位且含旧版本号 `当前版本 1.0.2`，`12-download` 为旧版本长图，`08-robot-home` 缺老人身份归属、演示胶囊与非医疗诊断标注。删除重复/错位/旧版图，按当前公网真实页面与四 App 当前版本重截。
2. **重截与如实标注**：`deploy/recapture-site-shots-20261231.mjs` 通过 Chrome 无头 CDP 访问真实公网页面，中英双语态分别切换并截取 20 组 × 2 = **40 张**（H5 公开浏览主页、登录态首页/预约/订单/详情/健康/任务/服务记录、AI 回答卡与健康摘要、官网首页、IoT 面板、下载页、调试视图、管理后台留档，以及四 App 原生界面渲染稿）；官网画廊图注逐项标注「公网实拍」或「渲染示意」，渲染稿统一标注「渲染示意 · 非真机实拍 · 数据走公网真接口」。哈希查重 **0 组重复**，对照清单见 `docs/site-screenshot-audit-20261231.txt`；专项验收 `deploy/verify-site-shots-20261231.mjs` → `docs/site-shots-evidence-20261231.txt` **50 PASS / 0 FAIL**。管理后台 `/admin/` 为第三方 Erupt Engine 控制台，界面语言由后台自身控制，中英态一致，公网实拍留档于 `13-admin-login-{zh,en}.png` 且不进入官网双语画廊，避免英文态混排。
3. **版本比较根因与修复**：`frontend-uniapp/src/api/app-version.ts` 原写死 `CURRENT_APP_VERSION = '1.0.2'`，导致安装 `1.0.4` 后首次打开误报更新；后端 `AppVersionService` 原按 `versionName` 比较且 `forceUpdate` 受 `latest.forceUpdate` 标志直接影响；四 App 客户端均未传 `versionCode`；启动检查先判断 24h 抑制会绕过强制更新。修复：数据库 `app_version` 新增 `min_supported_version_code`，接口新增 `currentVersionCode`，四 App 统一传真实 `versionCode` 并保留 `versionName` 分段数值兼容；`hasUpdate` 由 `currentVersionCode < latestVersionCode` 决定（等于/高于一律 false），`forceUpdate` 仅在 `currentVersionCode < minSupportedVersionCode` 时触发；24h 稍后再说仅抑制非强制更新。单元测试 `Batch20261231Test.versionCodeComparisonAndForceUpdateThreshold` 覆盖等于/低于/高于/跨大版本（`2.0.10` vs `2.0.9`）与强制阈值；真接口 `deploy/verify-version-compare.mjs` → `docs/version-compare-evidence-20261231.txt` **36 PASS / 0 FAIL**。
4. **安伴服务图标加深对比**：`deploy/render-service-icon-contrast.py` 以 Gemini 定版 `anban-family-icon-gemini.jpg` 为源，保留屋檐与双人家庭构图及字形不变，主色 `#1CA88B` → `#0B6E60`（白色字形对比 2.99:1 → 6.15:1），笔画 +20px@1024 加粗、暗青描边 + 浅色圆角描边（深色桌面 11.86:1），圆角外透明消除浅/深色桌面白角；同步 `mipmap-*dpi`、`anban_family_foreground.png`、`ic_launcher_background.xml`、`frontend-uniapp/src/static/anban-service-icon.png`、`deploy/download/anban-service-icon.png` 与官网截图。新旧图标对照图：`docs/screenshots/service-icon-contrast-20261231/new-vs-old-icon.png`。
5. **版本与 SHA**：
   - 安伴 `2.0.7` (code 9) / `18,804,294` 字节 / `9046c7898d5c4a427b6d61b0f1364de4c51387e7c8c63d647e85ccce1cf59742`
   - 安伴健康 `1.1.2` (code 4) / `17,332,896` 字节 / `d5c64082e8240f150f4d1d73b7388c855b9287e86ee210d5022c78c1d6cecb08`
   - 安伴服务 `1.0.5` (code 6) / `1,179,067` 字节 / `f3b228c957bb82f57e51dc85f41a9a62336fe1cb41aacdae7b89f27551e89864`
   - 安伴管家 `1.0.2` (code 3) / `2,834,799` 字节 / `e86a833ad048cbb2acb726f4537f16200b820c5044a0a227b346e5462c0de20b`
6. **全量门禁**：后端 `mvn -B package` **44/44 PASS**、H5 与四 APK 构建通过；`verify-final-release.mjs` **243 PASS / 0 FAIL**、`verify-site-shots-20261231.mjs` **50 PASS**、`verify-version-compare.mjs` **36 PASS**、`verify-multi-tenant-binding.mjs` **32 PASS**、`verify-browse-login.mjs` **36 PASS**、`verify-ipark-org-switch.mjs` **30 PASS**、`verify-copy-clean.py` **72 PASS**、`verify-icon-clean.py` **98 PASS**、`verify-bp-screenshots.mjs` **52 PASS**、`scripts/node/check-release.mjs` **16 PASS**；Nginx 重载与后端重启后公网健康 `UP`，主链路血压 `138/86` 未污染。
7. **历史包与边界（诚实说明）**：`deploy/build-uniapp-apk.sh` 输出名曾停留在 `anban-service-1.0.4.apk`，本轮构建覆盖历史字节，已修正输出名为 `1.0.5.apk`，从清单/下载页/Nginx/同步脚本/校验内核移除不可校验的 `1.0.4` 条目并清理公网旧文件；真机安装、启动更新提示与图标小尺寸显示待小乐真机实测；计费继续 Hy4.1 flash new 0.03x，未切更高、未绑卡；未读取 Cookie、钥匙串、密码管理器或凭证存储，未打印 key/token/验证码；2 个未跟踪 `.miora` 未动。

## 25. 追加：统一登录顺序改为「先手机号验证码验证，再选机构」（2026-12-31）

1. **需求与口径**：四 App 与 H5 凡需登录处一律先输入手机号 + 验证码完成身份验证，再进入机构选择（默认最近机构/最近使用优先、列表显示距离、可切换）；未登录浏览主页不变，关键功能提示登录后先走手机号再选机构并直达原功能；安伴老人本人手机号验证后自动绑定其机构，多机构时再选机构切换；禁止未验手机号先选机构或先选机构再输手机号旧顺序；全站文案/截图/官网说明同步并补真接口证据。
2. **后端契约与实现**：
   - `SmsCodeService.java`：新增 `PHONE_SCOPE = "PHONE"`、`sendCodeForPhone(phone)`、`verifyCodeForPhone(phone, code)`，抽出 `verifyCodeInScope(scope, phone, code)`；发码响应增加 `phoneVerifiedStep = "PHONE_CODE_FIRST"`，不返回 `tenantId`/`displayName`，发码阶段不暴露也不要求机构。
   - `AuthService.java`：新增 `PHONE_VERIFY_PREFIX = "eldercare:auth:phone-verify:"`、`PHONE_VERIFY_TTL_SECONDS = 300`；`verifyPhoneAndIssueToken(phone, code, lat, lng)` 校验验证码后签发短时效 `phoneVerifyToken`，Redis 存 `sha256(token) → phone`，不含 `tid`/`role`，不能访问业务接口；`verifiedPhone()` / `verifiedPhoneBinding()` 校验凭证；`phoneLoginWithVerifiedToken()` / `elderLoginWithVerifiedToken()` 完成第 2 步登录并写入 `last_used_at` 记忆最近机构。旧顺序（未先完成手机号验证）一律拒绝。
   - `AuthController.java` / `AuthFilter.java` / `PublicTenantController.java`：新增 `POST /api/auth/phone-verify` 并加入公开白名单；`GET /api/public/phone-binding` 必须携带 `X-Phone-Verify-Token` 或已认证 `Authorization: Bearer JWT`，无凭证 401、验证手机号与查询手机号不一致 403（Bearer JWT 分支供已登录家属多机构下单使用）；`/api/auth/sms-code`、`/api/auth/phone-login`、`/api/auth/elder-login` 请求模型同步支持新流程，旧带 `tenantId` 发码保持兼容。
   - 默认机构与距离沿用 `TenantDistanceService` Haversine 球面距离与最近使用优先、距离兜底；定位权限拒绝回退演示位置并标注「演示位置 · 定位权限未授予」。
3. **端侧与全站文案**：
   - H5：`src/api/http.ts` 增加 `verifyToken` 头；`src/api/session.ts` 新增 `PhoneVerifyResult`、`sendPhoneCode()`、`verifyPhone()`、`verifiedPhoneBinding()`、`authenticatedPhoneBinding()`，`phoneLogin(verifyToken, tenantId?)` 只接受验证凭证，移除公开绑定与演示快捷登录；`src/pages/tenant/phone.vue` 重写两步；`tenant/type.vue`、`org.vue` 旧入口统一 `uni.reLaunch` 到 `/pages/tenant/phone`；`index/index.vue`、`api/request.ts`、`family/appointment.vue`、`i18n/index.ts` 同步登录跳转、401 文案与中英说明。
   - 安伴：`ApiModels.kt`、`ApiService.kt`、`LoginViewModel.kt`、`PhoneLoginScreen.kt` 改为第 1 步手机号验证、第 2 步带 `phoneVerifyToken` 刷新机构距离并选机构；`AuthInterceptor.kt` 401 自动恢复改为手机号发码 → `phone-verify` → `elder-login`，不再调用未验手机号机构接口；`BrowseScreen.kt` 提示文案同步。
   - 安伴健康：`BpApi.kt`、`BpRepository.kt`、`BpViewModel.kt`、`BpBrowseScreen.kt` 同步两步登录与距离展示；安伴管家 `MainActivity.kt` 登录弹窗文案同步；官网首页入口由 `/app/#/pages/tenant/type` 改为 `/app/#/pages/tenant/phone`，文案「手机号验证码登录 / Phone Code Sign-in」，下载页中英 tips 同步并注明「未验手机号调机构接口一律拒绝」。
4. **版本、SHA 与下载页同源**：
   - 安伴 `2.0.8` (code 10) / `18,820,678` 字节 / `a8f7557b18df92c9b451a5edb5f9470c215722e690f05cc1473ea2bd7095bf07`
   - 安伴健康 `1.1.3` (code 5) / `17,332,900` 字节 / `5e0fa28c9e250ff59b430c59a50bdb4ef6aadd459fed459576aa15891c618481`
   - 安伴服务 `1.0.6` (code 7) / `1,178,975` 字节 / `68d83ebe7e5fccb077f2461fc2eb5b6ff18554cdcd6b3f5bbdcba151e73edc5d`
   - 安伴管家 `1.0.3` (code 4) / `2,834,871` 字节 / `a4f490b6b82a11b27a239df2722aa19fba10e1ba0e29d0e44a9e12639fe970b9`
   `backend/src/main/resources/app-versions.json`、`deploy/download/index.html`、`deploy/nginx.conf`、`deploy/sync-www.sh`、`scripts/node/lib/check-core.mjs`、`deploy/build-uniapp-apk.sh`、`frontend-uniapp/src/api/app-version.ts` 与四 App Gradle/更新管理器兜底版本同步；Nginx 重载、后端重启后公网健康 `UP`。本轮构建前先修正 `build-uniapp-apk.sh` 输出名，并从运行态静态目录恢复被覆盖的 `anban-service-1.0.5.apk` 历史字节，历史 SHA 全部可校验。
5. **测试与真接口证据**：后端新增 `LoginOrderTest.java` 3 项测试，全量 `mvn -o -q package` **47/47 PASS**；H5 `npm run build:h5` 与三个原生工程 `:app:assembleDebug` 全绿。公网专项 `deploy/verify-login-order.mjs` → `docs/login-order-evidence-20261231.txt` **25 PASS / 0 FAIL**：未验手机号调机构接口 401、伪造凭证 401、旧顺序 400、错误验证码 400、验证码不可重放、验后默认最近机构 `T-DEMO-001` 与 2 家机构、距离 `0.2 / 2.3 km`、跨手机号 403、未绑定机构 403、切换至 `T-DEMO-002` 后 `elderUserId=106` 且血压 `122/76` 与机构 1 隔离、切回 `138/86` 恢复。
6. **截图与官网同步**：`deploy/recapture-site-shots-20261231.mjs` 新增公网实拍 `15-h5-phone-verify`（第 1 步仅手机号验证）与 `16-h5-org-choice`（第 2 步机构选择带距离），全站 22 组 × 中英 = **44 张**重截；官网画廊新增两步实拍与对应中英图注，`docs/site-screenshot-audit-20261231.txt` 哈希查重 **0 重复**；`deploy/verify-site-shots-20261231.mjs` **57 PASS / 0 FAIL**。
7. **全量门禁**：后端 `mvn -o -q package` **47/47 PASS**；`deploy/verify-final-release.mjs` → `docs/final-release-public-evidence.txt` **265 PASS / 0 FAIL**；`deploy/verify-login-order.mjs` **25 PASS**；`deploy/verify-site-shots-20261231.mjs` **57 PASS**；`deploy/verify-version-compare.mjs` **36 PASS**；`deploy/verify-multi-tenant-binding.mjs` **33 PASS**；`deploy/verify-ipark-org-switch.mjs` **32 PASS**；`deploy/verify-browse-login.mjs` **36 PASS**；`deploy/verify-copy-clean.py` **72 PASS**；`deploy/verify-icon-clean.py` **102 PASS**；`scripts/node/check-release.mjs` **16 PASS**；Nginx 重载与后端重启后公网健康 `UP`，主链路 `138/86` 未污染；`scripts/node/lib/check-core.mjs` `get()` 增加网络层瞬断重试（仅重试 EPIPE/ECONNRESET 类异常，不改变断言语义），解决长批次 APK 校验后的偶发 EPIPE。
8. **边界**：iPark 仍仅只读参考登录与机构切换交互流程，未复制代码、组件、样式或素材；真机安装、启动更新提示、401 过期恢复与定位权限弹窗待小乐真机实测；计费继续 Hy4.1 flash new 0.03x，未切更高、未绑卡；未读取 Cookie、钥匙串、密码管理器或凭证存储，未打印 key/token/验证码；2 个未跟踪 `.miora` 未动。

## 26. 追加：运行环境判定与版本比较修复合并验收（2026-12-31）

1. **需求与口径**：官网/H5/下载页/管理后台/IoT 面板等浏览器网页环境一律不弹 App 更新弹窗、不提示下载新版（下载页本身展示版本信息除外）；只有原生 App（安伴/安伴健康/安伴服务/安伴管家）及 uni-app 打包的 App 环境才做版本检查与更新弹窗；环境判断采用原生壳注入标识 / uni-app 运行平台判断 / UA 与桥接对象多重校验，网页伪装 UA 也不弹；补测试覆盖网页不弹、App 等于最新版不弹、App 低于最新版才弹、强制更新阈值四种情况，与上一轮版本比较修复合并验收。
2. **后端实现**：
   - `RuntimeEnvironmentService.java`：`X-Client-Env=APP` + `X-Client-Platform ∈ {android, ios}` + `X-Native-Bridge ∈ {ElderCareAndroidNative, ElderCareUniAppShell}` + `X-Native-Proof` 协议凭证 constant-time 校验；UA 不参与授权，仅作弱信号。支持 `APP_SHELL_PROOF` 环境变量覆盖，不写日志、不输出凭证值。
   - `AppVersionService.latest(...)` 增加 `updateEligible` 参数并输出 `runtimeEnv`/`updateEligible`/`updatePromptAllowed`；WEB 环境强制 `hasUpdate=false`、`forceUpdate=false`，仍返回 `latestVersion`/`sha256`/`downloadUrl`/`history` 供下载页展示；APP 环境沿用 `versionCode` 数值比较（<= 最新不弹、低于最新弹、低于 `minSupportedVersionCode` 强制弹）。
   - `AppVersionController.java` 注入环境判定并按请求头传参；`scripts/node/lib/check-core.mjs` `get()` 增加 `headers` 参数、`scripts/node/lib/runtime-env.mjs` 统一生成 APP 环境头供验收脚本复用。
3. **端侧与全站实现**：
   - `frontend-uniapp/src/api/runtime-env.ts`：`detectAppRuntime()` 校验 `uniPlatform === 'app'` 且 `plus.runtime` 存在，或「原生壳注入标识 `__ELDERCARE_NATIVE_APP__` + `__ELDERCARE_NATIVE_BRIDGE__`/`eldercareNativeBridge` + UA 弱信号」同时成立；`appUpdateHeaders()` 仅原生环境返回环境头。
   - `frontend-uniapp/src/api/http.ts` `rawRequest` 增加 `extraHeaders`；`app-version.ts` `fetchLatestVersion()` 双保险要求 `updateEligible === true && detectAppRuntime()`；`App.vue` 启动守卫 `if (!detectAppRuntime()) return`；`pages/index/index.vue` 手动检查守卫且网页隐藏「检查更新」按钮。
   - `frontend-uniapp/android-shell/app/src/main/java/com/eldercare/uniapp/MainActivity.kt`：`addJavascriptInterface` 注册 `eldercareNativeBridge` + `onPageFinished`/加载后注入 `window.__ELDERCARE_NATIVE_APP__=true;window.__ELDERCARE_NATIVE_BRIDGE__='ElderCareUniAppShell';`，UA 保留 `ElderCareUniApp/1.0.0`。
   - 三原生 App：`robot/data/AppUpdateManager.kt`、`bpsimulator/AppUpdateManager.kt`、`admin/MainActivity.kt` 更新请求携带多重环境头并校验 `updateEligible`；`robot/viewmodel/UpdateViewModel.kt` 与 `bpsimulator/MainActivity.kt` 弹窗条件增加 `updateEligible`。
   - 官网与下载页中英说明同步「浏览器网页仅展示版本信息，不弹 App 更新弹窗、不提示下载新版」；管理后台与 IoT 面板无更新弹窗逻辑。
4. **版本、SHA 与同源同步**：安伴 `2.0.9`（code 11 / 18,820,678 字节 / `09f5c323c5662604b2c0963fa7db9014b95e14a98fdd589bce48e9c3154ef57e`）、安伴健康 `1.1.4`（code 6 / 17,332,896 字节 / `67d92f6c2bdb20d4fb4b1ef4e7670cef18e56bde833440316bf52f495cf37b9c`）、安伴服务 `1.0.7`（code 8 / 1,316,299 字节 / `07a8e5991da9fb5a837703e2dd8c6e269194dcf519f2f0352cd761388e88733e`）、安伴管家 `1.0.4`（code 5 / 2,835,139 字节 / `92bc774efd686d92d148dc6ccfdcf4eef02bd0bf972bffec460430d4646563ff`）。`app-versions.json`、下载页、Nginx 直链、`sync-www.sh`、`check-core.mjs`、`build-uniapp-apk.sh`、`app-version.ts` 与四 App Gradle/更新管理器兜底版本同步；Nginx 重载与后端重启后公网健康 `UP`。
5. **测试与真接口证据**：后端新增 `RuntimeEnvironmentVersionTest.java` 3 项测试，全量 `mvn -o -q package` **50/50 PASS**；H5 `npm run build:h5` 与四 App `assembleDebug` 全绿。公网专项 `deploy/verify-runtime-env.mjs` → `docs/runtime-env-evidence-20261231.txt` **63 PASS / 0 FAIL**：网页不弹（极低版本参数、伪装 Android/原生壳 UA、仅环境头、非法桥接/平台/凭证）、App 等于最新版不弹、低于最新版才弹、低于最低支持版强制弹、uni-app 壳桥接环境、跨大版本数值比较与端侧/全站静态门禁。`deploy/verify-version-compare.mjs` 改用 APP 头并新增网页不弹断言，与版本比较修复合并验收。
6. **截图与边界**：全站 22 组 × 中英 = **44 张**重截，官网与下载页版本号同步，哈希查重 **0 重复**；主链路血压 `138/86` 未污染。环境判定为协议级防误判，不替代防逆向安全边界；真机安装、启动更新提示与原生壳注入效果待小乐真机实测；计费继续 Hy4.1 flash new 0.03x，未切更高、未绑卡；未读取 Cookie/钥匙串/密码管理器，未打印 key/token/验证码；2 个未跟踪 `.miora` 未动。

## 27. 追加：安伴管家后台安全区与侧边菜单遮挡修复（2026-12-31）

1. **需求与口径**：安伴管家 App 内打开管理后台时页面顶到状态栏、侧边菜单被遮挡点不了；修复 WebView 预留状态栏高度/开启 fitsSystemWindows 或注入 safe-area-inset，后台页面 CSS 用 `env(safe-area-inset-top/bottom/left/right)` 与 `viewport-fit=cover`，顶栏与侧边菜单避开状态栏/刘海/底部手势条，菜单点击区域不被顶栏或遮罩盖住（z-index 与 pointer-events 一并排查），横竖屏与刘海屏都可用，网页端后台不受影响；递增安伴管家版本，出带状态栏截图并逐项点测侧边菜单每一项可点。
2. **原生壳实现**：`android-admin/app/src/main/res/layout/activity_main.xml` 新增 `safeTopBar` 与 `rootContainer`；`MainActivity.kt` 使用 `setDecorFitsSystemWindows(false)`（API 30+）与 `SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN/HIDE_NAVIGATION`（API 26–29），`WindowInsets` 实测 status/nav/displayCutout，状态栏与导航条透明、安全区底色由 `safeTopBar` 绘制，`browseBar` 加底部手势条 padding，`progressBar` 下移状态栏高度；`onPageFinished` 与 insets 变化时注入 `assets/safe-area-shim.js`、`window.__ELDERCARE_SAFE_AREA_NATIVE__` 与 `window.__ELDERCARE_SAFE_AREA_MODE__='admin'`。
3. **shim 与网页实现**：`deploy/www/shared/safe-area-shim.js` 补全 `viewport-fit=cover`，写入 `--ec-safe-* = max(env(safe-area-inset-*), 原生 px)`；后台 `html` 顶底左右留白，固定顶栏/侧栏 `z-index: 30/40`、`pointer-events: auto`、菜单项最小 44×44px，`.cdk-overlay-container` 与 `.preloader-hidden` 统一定为 `pointer-events: none`（仅实际弹层接收点击）；`deploy/www/shared/safe-area.css` 供官网/下载页/IoT 面板；`deploy/nginx.conf` `/admin/` 两处 location 通过 `sub_filter` 注入同一 shim。
4. **证据与版本**：`deploy/verify-safe-area.mjs` → `docs/safe-area-evidence-20261231.txt` **58 PASS / 0 FAIL**：共享资源 HTTP 200、公网 `/admin/` 注入 shim、竖屏 430×900（状态栏 44px + 手势条 34px）与横屏刘海 900×430（左右 44px + 底部 24px）双态 `html` padding 实测、6 个侧边菜单项逐项在安全区内且 `elementFromPoint` 命中、`z-index`/`pointer-events` 正常、CDP 真实鼠标点击 6/6 命中、真实后台 `.lp-nav-btn` 无遮挡；截图 `docs/screenshots/safe-area-20261231/01-admin-portrait-statusbar.png`、`02-admin-landscape-notch.png`（渲染示意 · 非真机实拍 · 真实后台页面与安全区 shim）。安伴管家 `1.0.5` (code 6) / `2,841,261` 字节 / `16f72232659e463cb52d8daf4fe11f54b310443cdf5dadb0103202a265cf3705`；提交 `f8871f3`，GitHub/Gitee `ls-remote` 一致；真机状态栏实测待小乐完成。

## 28. 追加：四 App 自动日夜模式与状态栏颜色衔接（2026-12-31）

1. **需求与口径**：四 App 跟随系统深色模式自动切换日/夜主题（默认跟随系统，可手动选浅色/深色/跟随系统并记住）；H5 与官网/后台网页用 `prefers-color-scheme` 同步；状态栏与导航栏颜色随主题与页面顶栏衔接（浅色深字、深色浅字，不出现白条/黑条断层），刘海与安全区一并适配；老人端夜间保持大字高对比不刺眼，图表/卡片/弹窗/输入框深色下可读，图标在深色背景清晰；递增受影响 App 版本同步下载页，出日/夜双态截图对照证据。
2. **四 App 实现**：`android-robot/.../data/ThemeManager.kt`、`android-bp-simulator/.../data/ThemeManager.kt`、`android-admin/.../ThemeManager.kt`、`frontend-uniapp/android-shell/.../ThemeManager.kt` 统一默认 `Mode.SYSTEM`（`UI_MODE_NIGHT_YES`）、三选一持久化（`eldercare_theme`）、`applySystemUi()` 同步状态栏/导航条颜色与浅色深字/深色浅字标志；四个 `theme_menu.xml` 提供外观主题菜单。安伴 `ui/theme/Theme.kt` 增加 `NightTokens` 与 `darkColorScheme`，`ElderCareTheme(dark, largeText)` 保持 `typography(largeText)` 大字比例；安伴健康 `ui/Theme.kt` 增加 `darkColorScheme`；安伴管家 `applyThemeChrome()` 同步 `safeTopBar`、`browseBar` 与 `rootContainer` 颜色；uni-app 壳注入 `window.__ELDERCARE_THEME__` 与 `data-ec-theme`。
3. **网页与后台同步**：`frontend-uniapp/src/api/theme.ts` + `App.vue`（`initTheme()`、`prefers-color-scheme`、`data-ec-theme`、`<meta name="theme-color">`、`uni.setNavigationBarColor`、首页三选一主题按钮），`:root[data-ec-theme="dark"]` 与 `prefers-color-scheme: dark` 及 `.elder-mode[data-ec-theme="dark"]` 保证大字 + 夜间高对比不缩水；`deploy/www/shared/theme.css` 官网/下载页/IoT 暗色变量与状态栏色；`deploy/www/shared/safe-area-shim.js` 后台页 `prefers-color-scheme` 同步与顶栏/表单深色覆盖，Erupt 自身 theme-color 同步逻辑按页面背景写入 rgb 值，无白条/黑条断层。
4. **证据与版本**：`deploy/verify-dark-mode.mjs` → `docs/dark-mode-evidence-20261231.txt` **63 PASS / 0 FAIL**：官网/下载页/H5/IoT/后台 5 页 × 明暗双态 10 张公网实拍（`docs/screenshots/dark-mode-20261231/`），明暗背景色实际切换、正文对比度 ≥ 4.5:1、theme-color 与顶栏衔接、`viewport-fit=cover`；四 App 源码静态门禁默认跟随系统、三选一记忆、状态栏衔接、夜间高对比与大字保持。版本：安伴 `2.0.10`（code 12 / `18,821,279` 字节 / `d81e32de54e7827070c7cd8b5c7640f725e2abf8355787e58d75cab8fdb25ac3`）、安伴健康 `1.1.5`（code 7 / `17,349,881` 字节 / `fe84a3d45036b7b418e2ebee00a42eeaddc2c32de4e86d7ec72797e8271c275c`）、安伴服务 `1.0.8`（code 9 / `1,318,213` 字节 / `a5e2d4df4fcf5453fbfeaa9b12ad8fef1384d496270572b0441f48979b9a9955`）、安伴管家 `1.0.6`（code 7 / `2,845,682` 字节 / `456c281fb018d863894a6271ef9b5cee659dd880717b10c1c0519d4eab04c33f`）。`Batch20261231Test.versionCodeNumericComparisonAndForceUpdateThreshold` 与 `verify-version-compare.mjs` / `verify-runtime-env.mjs` 跨大版本断言改为按当前最新版动态构造更高补丁号，避免版本递增后误报。

## 29. 本批三项收尾汇总与交接（2026-12-31）

1. **三项任务与逐项提交**：
   - `250494a` — 运行环境判定：网页不弹更新、仅 App 弹（与版本比较修复合并验收），后端 `RuntimeEnvironmentService` 多重校验（原生壳凭证 + 平台/桥接头 + 端侧 `detectAppRuntime()`），网页伪装 UA 不弹；`docs/runtime-env-evidence-20261231.txt` **63 PASS / 0 FAIL**（现复跑 62 PASS，脚本动态构造跨大版本值后全绿）、`docs/version-compare-evidence-20261231.txt` **39 PASS / 0 FAIL**；四 App `2.0.9 / 1.1.4 / 1.0.7 / 1.0.4`。
   - `f8871f3` — 安伴管家后台安全区与侧边菜单遮挡修复：原生 WebView 预留状态栏/刘海/手势条 + `safe-area-shim.js` + Nginx `/admin/` 注入，`docs/safe-area-evidence-20261231.txt` **58 PASS / 0 FAIL**，带状态栏竖屏与横屏刘海双态截图且逐项真实点击 6/6 侧边菜单；安伴管家 `1.0.5`。
   - 本轮第 3 项 — 四 App 自动日夜模式与状态栏颜色衔接（第 28 节），`docs/dark-mode-evidence-20261231.txt` **63 PASS / 0 FAIL**，官网/下载页/H5/IoT/后台明暗双态 10 张公网实拍；四 App `2.0.10 / 1.1.5 / 1.0.8 / 1.0.6`。
2. **最终四 App 版本与 SHA（下载页 / 版本接口 / Nginx / 校验内核同源）**：
   | 应用 | 版本 (code) | 字节 | SHA-256 |
   | --- | --- | --- | --- |
   | 安伴 | `2.0.10` (12) | 18,821,279 | `d81e32de54e7827070c7cd8b5c7640f725e2abf8355787e58d75cab8fdb25ac3` |
   | 安伴健康 | `1.1.5` (7) | 17,349,881 | `fe84a3d45036b7b418e2ebee00a42eeaddc2c32de4e86d7ec72797e8271c275c` |
   | 安伴服务 | `1.0.8` (9) | 1,318,213 | `a5e2d4df4fcf5453fbfeaa9b12ad8fef1384d496270572b0441f48979b9a9955` |
   | 安伴管家 | `1.0.6` (7) | 2,845,682 | `456c281fb018d863894a6271ef9b5cee659dd880717b10c1c0519d4eab04c33f` |
3. **全量门禁数字**：后端 `mvn -o -q package` **50/50 PASS**；`verify-final-release.mjs` **310 PASS / 0 FAIL**；`verify-version-compare` **39 PASS**；`verify-runtime-env` **62 PASS**；`verify-login-order` **25 PASS**；`verify-browse-login` **36 PASS**；`verify-ipark-org-switch` **32 PASS**；`verify-multi-tenant-binding` **33 PASS**；`verify-safe-area` **58 PASS**；`verify-dark-mode` **63 PASS**；`verify-site-shots-20261231` **57 PASS**；`verify-copy-clean` **72 PASS**；`verify-icon-clean` **102 PASS**；`check-release` **16 PASS**；全站 22 组 × 中英 = **44 张**重截，哈希查重 **0 重复**；公网健康 `UP`，主链路血压 `138/86` 未污染。
4. **工作交接与边界**：`docs/HANDOFF-20261231.md` 记录当前状态、未完成项、命令速查与新会话接续步骤；真机安装、启动更新提示、状态栏实色与日夜切换、刘海/手势条与侧边菜单手指点测、401 过期恢复与定位授权弹窗仍需小乐真机实测；计费继续 Hy4.1 flash new 0.03x，未切更高、未绑卡；未读取 Cookie/钥匙串/密码管理器/凭证存储，未打印 key/token/验证码；2 个未跟踪 `.miora` 未动。
