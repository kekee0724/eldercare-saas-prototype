# AI 标识改造、官网多场景与设计原型区验收报告（2026-12-30）

**结论**：清单已全部落地并部署至 `https://eldercare.0520888.xyz/`。H5、机器人与 Android 四处入口显著标出「AI 语音助手」，回答卡统一带「AI 生成说明」；官网新增 AI 能力三场景区与「设计原型」区，架构图与页面原型均提供可编辑源文件及公网下载；本地后端测试 26/26 通过，H5 与 Android 构建通过，公网全部路径与源文件下载 200，语音查血压与健康摘要真实接口复测通过。下载页 APK 已替换为最新 SaaS 版（`2.0.0`，SHA-256 见第六节），双仓 push 核对一致。

**计费与红线**：全程保持 Hy4.1 flash new 0.03x，未切换更高费率模型、未绑卡、未自行加码；本轮未触发频控或额外上限提示。未读取浏览器 Cookie、钥匙串、密码管理器或任何凭证存储；仅通过既有部署方式 `source ~/.eldercare-demo/env` 注入本机运行时环境变量（不打印、不记录任何值）。仓库内 2 个未跟踪 `.miora` 文件未动、未提交。

---

## 一、做了什么

1. **后端 AI 口径与能力补齐**：`VoiceIntentService` 的 `disclaimer` 统一以「AI 生成说明：」开头；新增 `HEALTH_SUMMARY` 意图（规则模板汇总最近血压、心率、血糖，数值全读真实 MySQL，缺失项明确提示「暂无记录」）；`DeepSeekIntentClient` 同步白名单与系统提示词。同步修复 2 个既有测试对演示库行数的硬编码断言，改为与真实接口返回数一致。
2. **四处 AI 入口与 AI 回答卡**：H5 首页双按钮 + 回答卡、机器人首页与语音页 + 回答卡、Android 首页入口与语音页 + 回答卡、Android 渲染预览稿同步。
3. **官网 AI 能力多场景区**：`#ai-capabilities`，三场景卡片 + 实拍/渲染配图 + 全站统一「AI 生成说明」。
4. **官网「设计原型」区**：`#design-prototype`，Gemini 技术设计稿摘录与原文链接、真实部署架构图、H5/机器人/IoT/Android 页面原型图、真实页面入口链接、可编辑源文件下载。
5. **可编辑设计源文件与 README**：`docs/design/` 入仓 Mermaid `.mmd`、SVG 矢量源、PNG 预览图、4 份可编辑 HTML 原型与总览页；README 新增第 16 节说明格式、修改工具与重新渲染/替换流程，并更正第 15 节过时状态。
6. **截图、部署与双仓 push**：7 张核心验收截图 + Android 预览稿第 9 张 + 双语官网画廊截图；同步静态站点与 APK，双仓 commit/push 核对。

---

## 二、四处入口与回答卡改动位置

| 端 | 入口显著标识 | 回答卡「AI 生成说明」 | 改动文件 |
|---|---|---|---|
| H5 首页 | 「AI 语音助手 · 查血压」「AI 健康摘要」渐变双按钮 | 回答卡含「AI 回答：」+ 后端 `disclaimer`（含「AI 生成说明」）+ 医疗边界卡 | `frontend-uniapp/src/pages/index/index.vue`、`frontend-uniapp/src/i18n/index.ts` |
| 机器人 Web 模拟器 | 首页入口与语音页标题「AI 语音助手」 | 语音页静态说明 + 回答卡「AI 回答：」与 `disclaimer` | `robot-simulator/index.html`、`robot-simulator/app.js` |
| Android 原生 | 首页入口「AI 语音助手」；语音页顶栏「AI 语音助手」 | 语音页说明卡 + 回答卡「AI 回答」与「AI 生成说明」+ 医疗边界 | `android-robot/app/src/main/java/com/eldercare/robot/ui/HomeScreen.kt`、`VoiceScreen.kt` |
| Android 渲染预览稿 | 首页入口与第 9 屏「AI 语音助手」 | 第 9 屏 AI 回答卡（真实 `/api/voice/query` 数据） | `deploy/capture-android-saas-preview.mjs`、`docs/android-preview/saas-preview.html` |

后端统一口径：`backend/src/main/java/com/eldercare/service/VoiceIntentService.java`（`DISCLAIMER` / `DISCLAIMER_DEEPSEEK` 均以「AI 生成说明：」开头），`DeepSeekIntentClient.java` 白名单新增 `HEALTH_SUMMARY`。

---

## 三、官网 AI 能力三场景（按代码真实接线，不夸大）

| 场景 | 真实接线与演示路径 | 诚实边界 |
|---|---|---|
| 场景一 · AI 语音查血压 | H5 / 机器人 / Android「AI 语音助手」→ `POST /api/voice/query`（`mode=rule`）→ `VoiceIntentService` 读 MySQL 最近血压 → 「AI 回答」+「AI 生成说明」+ TTS 播报；配 `ai-voice-bp-zh.png`（公网实拍） | 浏览器/设备语音识别不可用可文字兜底；模型不生成健康数值 |
| 场景二 · AI 健康摘要 | H5 首页「AI 健康摘要」→ `HEALTH_SUMMARY` 意图 → 确定性规则模板汇总同一长辈的真实血压、心率、血糖；配 `ai-health-summary-zh.png`（公网实拍） | 缺失项提示「暂无记录」，不编造数值、不输出诊断结论，非医疗诊断依据 |
| 场景三 · AI 意图识别与工具调用 | `admin-erupt/.../ElderCareAiTools.java` 以 `@AiToolbox` + langchain4j `@Tool` 注册 `QUERY_LATEST_BP` 调用业务后端真实血压接口；`backend/.../SpringAiConfig.java` 与 `DeepSeekIntentClient.java` 经 Spring AI `ChatClient` 对接 DeepSeek，仅做意图枚举分类；配 `architecture.svg`（架构渲染图） | 当前公网未配置 `DEEPSEEK_API_KEY`，自动降级 `rule-keywords-prototype`；不冒充已接通大模型，所有数值来自 MySQL |

全站统一「AI 生成说明」口径写在官网 `#ai-capabilities` 底部卡片，且由 `/api/voice/query` 的 `disclaimer` 字段直接返回。

---

## 四、设计原型区与可编辑源文件

- **Gemini 技术设计稿**：官网摘录模块化单体、语音状态机、适老指标 3 条要点，并提供 `/design/gemini-design-20261230.md` 下载与 GitHub 仓库原文链接（源文 `docs/gemini-design-20261230.md`，不整篇堆砌）。
- **真实部署架构图**：`docs/design/architecture.mmd`（可编辑 Mermaid 源）、`architecture.svg`（矢量渲染源）、`architecture.png`（PNG 预览），按真实部署画出「官网/H5/机器人/Android → Cloudflare Tunnel → Nginx 127.0.0.1:18088 → Spring Boot 8081 → MySQL 3307 / Redis 6380」，并含 erupt-ai `@AiToolbox QUERY_LATEST_BP` 与 Spring AI / DeepSeek 可选意图分类链（虚线标注降级）。
- **页面原型图**：`docs/design/prototype-h5.html`、`prototype-robot.html`、`prototype-iot.html`、`prototype-android.html`、`prototype-overview.html` 与 `prototype-overview.png`，全部标注「可编辑原型稿 / 渲染（非实拍、非模拟器实拍）」。
- **真实页面入口**：官网 `/`、H5 `/app/`、机器人 `/robot/`、IoT `/iot/`、下载页 `/download/`，公网复测全部 200。
- **怎么改**：README 第 16.5 节写明工具（文本编辑器 / Mermaid Live / `npx @mermaid-js/mermaid-cli` / 浏览器开发者工具）、重新渲染命令（`node deploy/render-design.mjs`）、同步命令（`bash deploy/sync-www.sh`）与源文件路径。所有源文件不含密钥、真实个人信息或凭证。

---

## 五、本地测试与构建（全绿才部署）

| 项目 | 命令 | 结果 |
|---|---|---|
| 后端 | `JAVA_HOME=/opt/homebrew/opt/openjdk@17 mvn -B package`（注入本机 MySQL/Redis 运行时环境变量） | **26/26 通过，0 失败，0 错误**（新增 `voiceQueryReturnsHealthSummaryFromRealRecords`，并修复 2 个既有行数硬编码断言） |
| H5 | `npm run build:h5` | **Build complete** |
| Android | `ANDROID_HOME=.../.runtime/android-sdk ./gradlew :app:assembleDebug --no-daemon` | **BUILD SUCCESSFUL in 21s**（40 tasks，6 executed） |
| 设计预览图 | `node deploy/render-design.mjs` | 生成 `architecture.png`、`prototype-overview.png` |

后端部署按现有 launchd 机制执行 `launchctl kickstart -k gui/501/com.eldercare.backend`，未改动 `127.0.0.1:18088` Nginx 配置与保活脚本；`/api/system/health` 返回 `status=UP, mysql=UP, redis=UP`。

---

## 六、部署与公网复测证据

完整脱敏证据：`docs/ai-label-public-evidence.txt`（脚本 `deploy/verify-ai-label-live.mjs`，不记录令牌）。

- **入口 200**：`/`、`/app/`、`/robot/`、`/iot/`、`/download/`、`/admin/`、`/api/system/health` 全部 **HTTP 200**。
- **served 内容关键词**：`/` 含「AI 语音助手」与「AI 生成说明」= true；`/robot/` 含「AI 语音助手」= true；`/robot/app.js` 含「AI 生成说明」= true；`SERVED_KEYWORDS_PASS=true`、`SITE_AI_SCENES=true`、`SITE_DESIGN_PROTOTYPE=true`。
- **设计源文件下载 200（10/10）**：`/design/architecture.mmd`（2609 B）、`architecture.svg`（8084 B）、`architecture.png`（191145 B）、`gemini-design-20261230.md`（2344 B）、`prototype-h5.html`、`prototype-robot.html`、`prototype-iot.html`、`prototype-android.html`、`prototype-overview.html`、`prototype-overview.png` 全部 200。
- **AI 场景与画廊截图 200（5/5）**：`/shots/ai-voice-bp-zh.png`、`ai-health-summary-zh.png`、`01-h5-home-zh.png`、`08-robot-home-zh.png`、`10-robot-voice-zh.png`。
- **语音查血压真实接口复测**（脱敏，不记录令牌）：`demo-login` 200；`intent=LATEST_BLOOD_PRESSURE, engine=rule-keywords-prototype`，answer「最近一次血压为 138 比 86 毫米汞柱，测量时间 2026年12月30日 08:30。」，disclaimer「AI 生成说明：基于规则与关键词解析，演示数据全虚构，非医疗诊断依据」。
- **AI 健康摘要真实接口复测**：`intent=HEALTH_SUMMARY`，answer「AI 健康摘要：最近一次血压 138 比 86 毫米汞柱（2026年12月30日 08:30）；最近一次心率每分钟 76 次（2026年12月30日 08:32）；最近一次血糖 5.80 毫摩尔每升（2026年12月30日 07:40）。」

**APK 替换与校验（三方一致）**：

| 项 | 值 |
|---|---|
| 文件 | `/download/eldercare-robot-2.0.0.apk`（兼容副本 `eldercare-robot-1.0.0.apk` 同字节） |
| 版本 | `2.0.0`（versionCode 2） |
| 大小 | 18,512,020 字节（17.65 MB） |
| 源 APK / 公网下载 SHA-256 | `a23f548b147b2e7f31089ab7820b874798ceaece755a7cb0c7b4bb47c11403dd`（公网下载 HTTP 200） |

---

## 七、截图清单（`docs/screenshots/ai-label-20261230/`，复现 `node deploy/capture-ai-label-screenshots.mjs`）

| 文件 | 内容 | 类型标注 |
|---|---|---|
| `01-h5-ai-entry.png` | H5 AI 语音助手入口与 AI 健康摘要双按钮 | **公网实拍** |
| `02-h5-ai-answer.png` | H5 AI 回答卡（含「AI 回答」「AI 生成说明」与医疗边界） | **公网实拍** |
| `03-robot-ai-voice.png` | 机器人 AI 语音助手回答卡（含「AI 生成说明」与医疗边界） | **公网实拍** |
| `04-site-ai-scenes.png` | 官网 AI 能力多场景区（三场景卡片 + 配图 + 统一说明） | **公网实拍**（卡片内第三场景配图为架构渲染图） |
| `05-android-ai-voice.png` | Android AI 语音助手界面 | **渲染**（按 Compose/Material3 视觉令牌 1:1 渲染，非模拟器实拍） |
| `06-site-design-prototype.png` | 官网设计原型区（Gemini 摘录、架构图、原型图入口） | **公网实拍** |
| `07-architecture-readme.png` | 真实部署架构图（README 与官网同图） | **渲染**（按 `docs/design/architecture.mmd` 绘制的 SVG 渲染，非实拍） |
| `08-anban-icon-preview.png` | 「安伴」新图标预览页（主视觉、多尺寸、形状与深浅底适配） | **渲染**（由 `docs/design/anban-icon.svg` 浏览器渲染，非实拍） |
| `09-anban-android-home.png` | Android 安伴首页（「安伴 / 智慧养老服务」+ 心形微笑标识） | **渲染**（按 Compose/Material3 视觉令牌渲染，非模拟器实拍） |
| `10-anban-h5-brand.png` | H5 安伴品牌区（图标 + 安伴 + 智慧养老服务） | **公网实拍** |
| `11-anban-site-brand.png` | 官网安伴品牌区（顶部 brand + 首屏品牌徽标） | **公网实拍** |
| `12-android-recording-wave.png` | Android 录音波形 / 计时 / 取消与完成界面 | **渲染**（按 Compose/Material3 视觉令牌渲染，非真机实拍） |
| `13-android-permission-fallback.png` | Android 麦克风权限拒绝 + 去系统设置 + 诚实兜底提示 | **渲染**（按 Compose/Material3 视觉令牌渲染，非真机实拍） |
| `14-android-text-fallback.png` | Android 文字输入兜底 + AI 回答与 AI 生成说明 | **渲染**（按 Compose/Material3 视觉令牌渲染，非真机实拍） |

补充：`docs/screenshots/android-saas-preview/09-ai-voice.png`（Android 第 9 屏 AI 语音助手，**渲染**）；`docs/screenshots/i18n/` 下 `01-h5-home-*`、`08-robot-home-*`、`10-robot-voice-*`、`ai-voice-bp-*`、`ai-health-summary-*` 中英双语改造后截图（**公网实拍**）。

---

## 八、双仓 commit / push 核对

- 本轮代码、截图、设计源文件与证据合并为单个批量提交：`2680632`（`feat(ai): label AI entries and generation notes, add multi-scene site and editable design sources`，47 files changed），未逐文件提交。
- 本报告为紧随其后的文档提交；两笔提交一并推送至 `origin`（GitHub `kekee0724/eldercare-saas-prototype`）与 `gitee`（Gitee `kekeeTop/eldercare-saas-prototype`），push 后核对 `origin/main` 与 `gitee/main` 与本地 `main` HEAD 一致，最终 hash 见对话汇报与 `git log -1`。
- 2 个未跟踪 `.miora` 文件（`docs/screenshots/android-preview/01-home.miora`、`docs/screenshots/site/05-requirements-zh.miora`）未加入暂存区、未提交、未删除。

---

## 九、积分消耗、卡点与诚实边界

1. **积分与费率**：模型全程保持 Hy4.1 flash new 0.03x，未切换更高费率、未绑卡、未自行加码；本轮未触发频控或接近上限提示。本会话 WorkBuddy 界面显示的已消耗积分无法从工具侧读取，故不臆测具体数字；上一轮报告记录界面显示约 24.66 积分（0.03x，在今日额外 +100 额度内），本轮无付费生成能力调用。
2. **Android 模拟器实拍未做**：本机 Android SDK 无 `system-images/android-35/google_apis/arm64-v8a` 系统镜像且无 AVD；Android 截图为按 Compose/Material3 视觉令牌 1:1 渲染，非真机/模拟器实拍，已完成 `:app:assembleDebug` 与公网真实接口联调。
3. **DeepSeek / erupt-ai 边界**：公网演示未配置 `DEEPSEEK_API_KEY`，实际运行在 `rule-keywords-prototype` 规则模式；`erupt-ai` 的 `QUERY_LATEST_BP` 工具已注册于管理后台模块并调用真实血压接口，但不冒充已接通大模型自由问答；所有健康数值来自 MySQL，模型不生成数值或诊断结论。
4. **微信登录与生产短信**：微信登录仍未接通，仅演示绑定流程预览；生产短信服务商未接入，演示码固定 `246810`。
5. **架构图可编辑源**：提供 Mermaid `.mmd` 与矢量 `.svg` 两种可编辑源；本机无 `mmdc`，`architecture.svg` 按 `.mmd` 结构绘制并通过 `deploy/render-design.mjs` 渲染 PNG，README 已写明若安装 `mmdc` 可用 `npx @mermaid-js/mermaid-cli` 重新渲染 SVG。
6. **英文态既有遗漏**：H5 选机构类型页的中文机构类别标题在英文态下仍显示中文（既有 i18n 覆盖不全）；本轮 AI 入口与回答卡已做中英双语，未扩大范围改动其余历史词条。

---

## 十、追加：安伴换名与新图标预览（2026-12-30 晚）

### 10.1 图标预览与确认结论（已于第十二节定版发布）

- **确认结论**：小乐已选定 **Gemini 安伴横排屋檐字形版**（青绿底、白色屋檐弧线 + 白色「安伴」横排字形），并批准用该图标重打包更新下载页。上一轮错版原图与「青绿底白色心形微笑」预览方案均已被替换，不再作为品牌图标。
- **定版原图**：`docs/design/anban-icon-gemini-horizontal-eave.jpg`（1024×1024，SHA-256 `79e39db50e277a5244b83e96a8d7c48a3abf27e3fafb3223df7dc79313ac7a40`），由 `~/anban-icon-gemini-correct-79e39db5.jpg` 核对哈希一致后入仓（详见第十三节勘误）。
- **预览图（渲染）**：`docs/screenshots/ai-label-20261230/15-anban-selected-icon.png` 与 `08-anban-icon-preview.png`（主视觉 512、96/64/48/32 多尺寸、圆角/圆形/方形及深浅底对比）；预览页 `docs/design/anban-icon-preview.html`，重渲染脚本 `deploy/render-anban-icon.mjs`。
- **该阶段红线执行证据（历史）**：当时 `deploy/sync-anban-site.sh` 仅同步 `site / h5 / shared / design`，未触碰 `download/`；公网下载页 HTML 与 APK 保持旧值（`a23f548b...`、`18,512,020` 字节、`2.0.0`）。确认后已于第十二节正式替换下载页 APK 与图标。

### 10.2 三端换名一致：App 名「安伴」，副标题「智慧养老服务」

| 端 | 改动位置 | 落点 |
|---|---|---|
| Android | `android-robot/app/src/main/res/values/strings.xml`、`AndroidManifest.xml`、`ui/HomeScreen.kt`、`deploy/capture-android-saas-preview.mjs` | 桌面名 `app_name=安伴`、新增 `app_subtitle=智慧养老服务`；首页标题「安伴」+ 副标题「智慧养老服务」+ 定版字形图标；`android:icon`/`roundIcon` 指向新 `mipmap/ic_launcher`；渲染预览稿同步 |
| H5 | `frontend-uniapp/index.html`、`src/manifest.json`、`src/i18n/index.ts`、`src/pages/index/index.vue`、`src/static/anban-icon.png` | 页面标题「安伴 · 智慧养老服务」（manifest 同步）；导航与首页 Hero 中英双语同步（Anban / Smart Elder Care Service）；Hero 新增定版图标 + 「安伴」+「智慧养老服务」品牌区 |
| 官网 | `deploy/www/site/index.html`、`site.css`、`favicon.png`、`favicon.ico` | `<title>`、meta description、body 标题、顶部 brand（定版图标 + 安伴 / 智慧养老服务两行）、Hero 徽标、岗位要求段与页脚全部同步；英文态同步 Anban / Smart Elder Care Service |

### 10.3 本地 Android 重打包验证（历史预览包，最终发布包见第十二节）

- 命令：`ANDROID_HOME="$HOME/eldercare-saas-prototype/.runtime/android-sdk" ./gradlew :app:assembleDebug --no-daemon` → `BUILD SUCCESSFUL in 26s`。
- 历史本地 APK：`android-robot/app/build/outputs/apk/debug/app-debug.apk`，`2.0.0`（versionCode 2）、`18,934,722` 字节、SHA-256 `71563e3d5680291da6ff839019540f61682da38e48182a577cf72d1446a5c344`；当时仅本地验收，未替换下载页。
- 定版发布包：见第十二节（`2.0.1` / versionCode 3 / `cc89c21c...`）。
- H5 `npm run build:h5` 构建通过。

### 10.4 本轮部署与公网复测证据

- 部署脚本（历史预览阶段）：`deploy/sync-anban-site.sh`（红线保护，不覆盖 `download/`）；定版发布阶段使用 `deploy/sync-www.sh` 全量同步（见第十二节）。
- 公网 200：`/`、`/app/`、`/robot/`、`/iot/`、`/download/`、`/admin/`、`/api/system/health`；`/design/anban-icon-512.png`、`/design/anban-icon-192.png`、`/design/anban-icon-preview.html`、`/app/static/anban-icon.png` 全部 200（旧心形微笑 `/design/anban-icon.svg` 已移除）。
- served 内容：官网 homepage 含「安伴 · 智慧养老服务」，H5 产物含「安伴」，「AI 语音助手」「AI 生成说明」均保留；AI 语音查血压与 AI 健康摘要真实接口复测均 HTTP 200（详见 `docs/ai-label-public-evidence.txt`）。
- 截图复现：`node deploy/render-anban-icon.mjs`、`node deploy/capture-android-saas-preview.mjs`、`node deploy/capture-anban-screenshots.mjs`、`node deploy/capture-ai-label-screenshots.mjs`。

### 10.5 本轮红线与积分

- 模型全程保持 Hy4.1 flash new 0.03x，未切换更高费率、未绑卡、未自行加码；未触发频控或上限提示。WorkBuddy 界面显示的已消耗积分无法从工具侧读取，不臆测具体数字；本轮无付费生成能力调用。
- 未读取浏览器 Cookie、钥匙串、密码管理器或任何凭证存储；2 个未跟踪 `.miora` 文件未动、未提交、未删除。
- 诚实边界：Android 截图为按 Compose/Material3 视觉令牌渲染（本机无 Android 系统镜像与 AVD），图标预览为矢量渲染；该阶段下载页仍展示旧名与旧 APK，已在第十二节按小乐确认统一发布。

---

## 十一、追加：Android 语音修复（2026-12-30 晚）

### 11.1 真机问题根因

旧版 `VoiceScreen.kt` 的「点我说话」仅调用 `permissionLauncher.launch(RECORD_AUDIO)`：已授权但设备无系统识别服务时，只调用 `viewModel.setHint("这台设备暂不支持语音识别，请直接用下方文字查询")`，该提示位于页面下方且可能被滚动遮挡；无录音波形、计时、取消/完成交互，也拒绝后无权限说明与去设置引导。因此小乐真机实测表现为「点我说话无效果，设备不支持语音识别」。

### 11.2 修复内容（绝不点按无反应、绝不假装识别成功）

| 层 | 实现位置 | 行为 |
|---|---|---|
| 运行时权限 | `VoiceScreen.kt`、`AndroidManifest.xml` | 点按先检查 `RECORD_AUDIO`；未授权弹出系统权限请求；拒绝后展示「麦克风权限未开启」说明与「去系统设置」按钮（跳转 `Settings.ACTION_APPLICATION_DETAILS_SETTINGS`），从设置返回后 `ON_RESUME` 自动复核权限；`uses-feature android.hardware.microphone required=false` 允许无麦设备安装 |
| 录音交互（Muse 风格） | `VoiceScreen.kt`、`VoiceViewModel.kt` | 状态机 `IDLE / RECORDING / PROCESSING / PERMISSION_DENIED / ASR_UNAVAILABLE`；圆形麦克风按钮点按开始；Canvas 28 条实时波形（系统识别取 `onRmsChanged`，录音上传取 `MediaRecorder.getMaxAmplitude`）；`00:00 / 00:30` 计时；「取消」「完成」大按钮；30 秒自动完成；录音仅存 `cacheDir` 并在完成/取消/退出时删除 |
| 识别优先与兜底 | `VoiceScreen.kt`、`VoiceRepository.kt` | 优先系统 `SpeechRecognizer`（可用时用之，识别结果走现有 AI 意图链路；错误按 `ERROR_NO_MATCH / ERROR_NETWORK / ERROR_INSUFFICIENT_PERMISSIONS` 分类诚实提示）；无系统识别服务时用 `MediaRecorder` 录音，点「完成」上传 `POST /api/voice/asr`；当前后端无 ASR 服务，返回 `asrAvailable=false` 与「当前设备不支持语音识别，可打字输入」，不生成假文本 |
| 文字输入兜底 | `VoiceScreen.kt` | 输入框与「查询并播报」始终可用，权限拒绝/识别不可用时橙色边框高亮；识别文本或输入文本统一走 `VoiceViewModel.ask()` → `/api/voice/query`，显示「AI 回答」+「AI 生成说明」并 TTS 播报 |
| 后端 ASR 骨架 | `VoiceController.java`、`VoiceAsrService.java`、`NoopVoiceAsrService.java` | `POST /api/voice/asr`（multipart `audio`，需 Bearer 鉴权）；空文件 400、>10MB 413、读取失败 500；`NoopVoiceAsrService` 诚实返回不可用，不落盘音频、不伪造转写；保留接口以便后续接入真实 ASR |

### 11.3 本地测试、构建与公网接口验证（脱敏）

- 后端 `mvn -B package`：**28/28 通过**（新增 2 个 ASR 测试：未配置 ASR 时诚实返回 `asrAvailable=false` / `transcript=null` / 「当前设备不支持语音识别，可打字输入」；空音频 400 与未登录 401）。按 launchd 机制重启后端加载新接口，Nginx `127.0.0.1:18088` 与保活未改动。
- Android `:app:assembleDebug`：**BUILD SUCCESSFUL**。`aapt2 dump badging` 校验 `application-label:'安伴'`、`RECORD_AUDIO` 权限、`uses-feature-not-required: android.hardware.microphone`。
- 本地 APK（该阶段历史包）：`android-robot/app/build/outputs/apk/debug/app-debug.apk`
  - 版本：`2.0.0`（versionCode 2，包名 `com.eldercare.robot`），`18,934,722` 字节
  - SHA-256：`65dde88d08ce699a804b6f98acaf2d521ae57a4ff45cd2c8e8b77ea8744309b8`
  - 语音修复已包含在第十二节的定版发布包 `2.0.1`（`cc89c21c...`）中。
- 公网复测（3 字节占位音频，不含真实语音与个人信息，令牌不记录，详见 `docs/voice-fix-public-evidence.txt`）：
  - `POST /api/voice/asr` 未登录 → 401；已登录 → 200，`asrAvailable=false`，`transcript=null`，message「当前设备不支持语音识别，可打字输入」；0 字节音频 → 400。
  - `POST /api/voice/query` 文字查血压 → 200，`LATEST_BLOOD_PRESSURE`，含「AI 生成说明」。
  - 该阶段 `/download/eldercare-robot-2.0.0.apk` → 200，SHA-256 仍 `a23f548b147b2e7f31089ab7820b874798ceaece755a7cb0c7b4bb47c11403dd`；下载页 HTML SHA-256 仍 `8c9799c1dc6cb49fb4f449ab9f5bf8ca9f88419855789de8dfb6fda303b5fa49`（定版发布后已更新，见第十二节）。

### 11.4 请小乐真机复测的步骤与预期

1. **权限弹窗**：安装本地新 APK（或自行安装 `app-debug.apk`），首页 →「AI 语音助手」→ 点「点我说话」。首次进入应弹出系统「允许使用麦克风」权限弹窗；点「拒绝」应出现橙色「麦克风权限未开启」说明卡与「去系统设置」按钮，而不是无反应。
2. **去设置引导**：点「去系统设置」进入应用详情页开启麦克风权限，返回后提示更新为「麦克风权限已开启，请点『点我说话』开始」；若系统已永久拒绝，说明卡文案会明确提示需到系统设置开启。
3. **波形 / 计时 / 取消**：再次点「点我说话」——若设备有系统识别服务，显示「系统语音识别中」+ 实时波形 + 计时 +「取消」；若无系统识别服务，显示「正在录音」+ 波形 + `00:00 / 00:30` 计时 +「取消」「完成」大按钮。说话时波形随音量起伏，计时每秒递增；点「取消」应立即停止录音、删除临时音频并提示「已取消录音，可重新点按或打字查询」。
4. **完成与兜底提示**：无系统识别服务的设备点「完成」，应短暂显示「正在上传录音并尝试转写…」，随后出现「当前设备不支持语音识别，可打字输入」诚实提示，文字输入区橙色高亮；**不会显示伪造的识别文本或假的 AI 回答**。
5. **文字输入兜底链路**：在输入框保留或输入「帮我查一下上次量的血压」，点「查询并播报」，应显示真实血压数值与「AI 生成说明：规则与关键词解析，数值来自真实演示档案，非医疗诊断」，并 TTS 播报；输入「帮我生成健康摘要」同样走现有 AI 意图链路。
6. **系统识别设备（如有）**：说出「帮我查一下上次量的血压」，识别结果回填输入框并自动查询，显示 AI 回答与 AI 生成说明；识别失败时给出「没听清楚」或「系统语音识别网络不可用，可打字输入」提示，不静默失败。

### 11.5 截图、红线与积分

- 截图预览（**渲染**，按 Compose/Material3 视觉令牌渲染，非真机实拍，复现 `node deploy/capture-anban-voice-fix.mjs`）：`12-android-recording-wave.png`（录音波形/计时/取消与完成）、`13-android-permission-fallback.png`（权限拒绝/去系统设置/诚实兜底）、`14-android-text-fallback.png`（文字输入兜底/AI 回答与 AI 生成说明）。
- 该阶段红线：图标预览未确认前下载页未动；小乐确认后已在第十二节定版发布，语音修复随 `2.0.1` 包一并上线；2 个未跟踪 `.miora` 文件未动、未提交。
- 模型全程保持 Hy4.1 flash new 0.03x，未切换更高费率、未绑卡、未自行加码，未触发频控或上限；界面显示的已消耗积分无法从工具侧读取，不臆测具体数字；本轮无付费生成能力调用。未读取浏览器 Cookie、钥匙串、密码管理器或凭证存储。
- 诚实边界：本机无 Android 系统镜像与 AVD，无法执行真机/模拟器实拍，三张界面图为视觉令牌渲染图；真机权限弹窗、波形动画与识别服务差异需按 11.4 步骤由小乐实测；后端 ASR 为诚实骨架，未接入外部语音转写服务，不冒充已接通 ASR。

---

## 十二、定版发布：Gemini 安伴字形图标 + 重打包更新下载页（2026-12-30 晚）

### 12.1 定版发布结论

- 小乐已选定 **Gemini 安伴横排屋檐字形版**（青绿底、白色屋檐弧线 + 白色「安伴」横排字形）；上一轮错版原图与「青绿底白色心形微笑」预览方案已全面替换，不再作为品牌图标。
- 下载页、APK、官网、H5、Android 全部统一为「安伴 · 智慧养老服务」与定版图标；**待确认项已清零**。
- 定版发布包 `2.0.1`（versionCode 3）包含安伴换名、定版图标与 Android 语音修复（运行时权限、录音波形计时取消、ASR 诚实兜底、文字输入兜底），已上线公网下载页。

### 12.2 原图入仓与多端图标产物

| 项 | 路径 | 说明 |
|---|---|---|
| 选定原图 | `docs/design/anban-icon-gemini-horizontal-eave.jpg` | 1024×1024，371,436 字节；与 `~/anban-icon-gemini-correct-79e39db5.jpg` 哈希一致：`79e39db50e277a5244b83e96a8d7c48a3abf27e3fafb3223df7dc79313ac7a40` |
| 通用导出 | `docs/design/anban-icon-512.png`、`anban-icon-192.png`、`anban-icon-favicon.ico` | 由原图等比缩放，不重绘字形 |
| 预览与重渲染 | `docs/design/anban-icon-preview.html`、`deploy/render-anban-icon.mjs` | `node deploy/render-anban-icon.mjs` 一键重出全部图标与预览图 |
| Android 传统图标 | `android-robot/app/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png` | 48 / 72 / 96 / 144 / 192 px |
| Android 自适应图标 | `res/mipmap-anydpi-v26/ic_launcher.xml`、`res/drawable/ic_launcher_background.xml`、`ic_launcher_foreground.xml`、`res/drawable-nodpi/anban_icon_foreground.png` | 青绿 `#14A288` 背景 + 72dp 安全区内字形前景；首页品牌行另用 `res/drawable-nodpi/anban_brand_mark.png` |
| H5 | `frontend-uniapp/src/static/anban-icon.png`、`index.html` | 图标 192 PNG；favicon / apple-touch-icon 指向 `/app/static/anban-icon.png` |
| 官网 | `deploy/www/site/favicon.png`、`favicon.ico`、`index.html` | 顶部 brand 换 `<img src="/favicon.png">`；设计原型区新增原图 JPG、512 PNG、预览页下载链接 |
| 下载页 | `deploy/download/anban-icon.png`、`favicon.ico`、`index.html` | 品牌图标换为新图，favicon 同步 |

旧心形微笑 SVG `docs/design/anban-icon.svg` 已从仓库与部署目录移除；官网/H5/Android/下载页均无旧图标引用。

### 12.3 本地测试与构建（全绿才部署）

- 后端 `mvn -B test`：**28/28 通过**（本轮后端未改，复跑确认无回归）。
- H5 `npm run build:h5`：**DONE Build complete**；修正 `src/manifest.json` 的 `h5.title` 为「安伴 · 智慧养老服务」，产物 `<title>` 与新 favicon 均生效。
- Android `:app:assembleDebug`：**BUILD SUCCESSFUL in 25s**；`aapt2 dump badging` 校验 `package=com.eldercare.robot versionCode=3 versionName=2.0.1`、`application-label:'安伴'`、`RECORD_AUDIO` 权限。
- 本地 APK：`android-robot/app/build/outputs/apk/debug/app-debug.apk`
  - 版本：`2.0.1`（versionCode 3，包名 `com.eldercare.robot`）
  - 大小：`18,732,654` 字节（`17.87 MB`）
  - SHA-256：`cc89c21cafbd1065c48e786ef37986b10068a04e02beb6c8eaadb8a4d8c7c923`

### 12.4 下载页更新与部署公网复测

- 下载页 `deploy/download/index.html` 更新：标题与 H1「安伴 · 智慧养老服务」、版本 `2.0.1`（versionCode 3）、大小 `17.87 MB` / `18,732,654` 字节、SHA-256 `cc89c21c...`、下载按钮指向 `/download/anban-2.0.1.apk`、步骤 3 桌面图标说明、页脚与二维码旁调试链接同步。
- 部署：`deploy/nginx.conf` 的 APK 附件下载名更新为 `anban-2.0.1.apk`，同步至 `~/.eldercare-demo/nginx.conf`，`nginx -t` 通过并热重载；`deploy/sync-www.sh` 同步 site / h5 / robot / iot / download / shared / design 与新 APK。Nginx 仍仅监听 `127.0.0.1:18088`，launchd 保活未破坏。
- 公网复测全 200：`/`、`/app/`、`/robot/`、`/download/`、`/iot/`、`/admin/`、`/api/system/health`、`/favicon.ico`、`/favicon.png`、`/app/static/anban-icon.png`、`/download/anban-icon.png`、`/download/favicon.ico`、`/download/anban-2.0.1.apk`、`/design/anban-icon-gemini-horizontal-eave.jpg`、`/design/anban-icon-512.png`、`/design/anban-icon-preview.html`。
- APK 下载校验：`GET /download/anban-2.0.1.apk` → 200，`content-length: 18732654`，`content-disposition: attachment; filename="anban-2.0.1.apk"`，远端 SHA-256 `cc89c21cafbd1065c48e786ef37986b10068a04e02beb6c8eaadb8a4d8c7c923` 与本地完全一致。
- served 内容：官网含「安伴」24 处 /「智慧养老服务」7 处，H5 `<title>安伴 · 智慧养老服务</title>`，下载页含「安伴」17 处 /「智慧养老服务」4 处及版本、大小、SHA-256；AI 语音查血压与 AI 健康摘要真实接口均 200（详见 `docs/anban-release-public-evidence.txt` 与 `docs/ai-label-public-evidence.txt`）。

### 12.5 本轮截图清单（`docs/screenshots/ai-label-20261230/`）

| 文件 | 内容 | 标注 |
|---|---|---|
| `15-anban-selected-icon.png` | Gemini 安伴字形图标定版预览（主视觉、多尺寸、多形态、深浅底） | **渲染**（原图缩放渲染，非真机实拍） |
| `16-anban-download-page.png` | 公网下载页（新图标、安伴·智慧养老服务、2.0.1、17.87 MB、下载按钮、二维码） | **公网实拍** |
| `17-anban-android-icon.png` | Android 桌面图标与首页品牌行对照 | **渲染**（按 Compose/Material3 视觉令牌） |
| `09-anban-android-home.png` | Android 安伴首页（新图标 + 安伴/智慧养老服务） | **渲染**（非模拟器实拍） |
| `10-anban-h5-brand.png` | H5 安伴品牌区与新图标 | **公网实拍** |
| `11-anban-site-brand.png` | 官网顶部品牌与首屏（新图标） | **公网实拍** |
| `08-anban-icon-preview.png` | 定版图标多尺寸预览页（替换上一轮心形微笑预览） | **渲染** |

复现脚本：`node deploy/render-anban-icon.mjs`、`node deploy/capture-android-saas-preview.mjs`、`node deploy/capture-anban-screenshots.mjs`、`node deploy/capture-ai-label-screenshots.mjs`。

### 12.6 双仓核对、红线与积分

- 提交与推送：批量提交 `740c97c`（55 files changed，含原图、多端图标、下载页、构建配置、截图与证据），已 push 至 GitHub `origin` 与 Gitee `gitee`；`git ls-remote` 核对本地 / origin / gitee 三方一致 `740c97ccd640157e3dc90fa2cfc59373a1686feb`。2 个未跟踪 `.miora` 文件未动、未提交、未删除。
- 红线执行：模型全程保持 Hy4.1 flash new 0.03x，未切换更高费率、未绑卡、未自行加码，未触发频控或上限；WorkBuddy 界面显示的已消耗积分无法从工具侧读取，不臆测具体数字；本轮无付费生成能力调用。未读取浏览器 Cookie、钥匙串、密码管理器或任何凭证存储；2 个未跟踪 `.miora` 文件未动、未提交、未删除。
- 诚实边界：本机无 Android 系统镜像与 AVD，Android 首页/图标截图为视觉令牌渲染而非真机实拍；2.0.1 真机权限弹窗、录音波形与识别兜底仍需小乐按 11.4 步骤实测；后端 ASR 仍为诚实骨架，未接入外部转写服务。下载目录内历史旧 APK 文件保留未引用，下载页与新 Content-Disposition 均仅指向 `anban-2.0.1.apk`。

---

## 十三、追加勘误：图标用错更正与双版本发布（2026-12-30 深夜）

- **勘误结论**：小乐指出上一轮选定图标有误，正确定版为 **Gemini 横排屋檐字形版**（青绿底、白色屋檐弧线 + 白色「安伴」横排字形），对应原图 `~/anban-icon-gemini-correct-79e39db5.jpg`（SHA-256 `79e39db50e277a5244b83e96a8d7c48a3abf27e3fafb3223df7dc79313ac7a40`）。第十、十二节中关于图标形态、原图路径与哈希的描述已按此定版更正；仓内原图更名为 `docs/design/anban-icon-gemini-horizontal-eave.jpg`，旧错版原图已移除。
- **影响范围**：512 / 192 / favicon.ico、Android 各密度 `ic_launcher.png` 与自适应图标前景、首页品牌图、H5 `src/static/anban-icon.png`、官网 `favicon.png/.ico`、下载页 `anban-icon.png/.ico` 全部由新原图重新派生；文案中所有错误形态描述已统一为「横排屋檐字形」。
- **版本与下载页**：安伴原生版由 `2.0.1`（versionCode 3）递增至 `2.0.2`（versionCode 4）；`anban-2.0.1.apk` 字节保持与上一轮现网一致（18,732,654 字节，SHA-256 `cc89c21cafbd1065c48e786ef37986b10068a04e02beb6c8eaadb8a4d8c7c923`），仅作为历史版本链接保留。下载页同步新增「uni-app 跨端版」1.0.0 区块，完整构建、核验、公网复测与双仓结果见 `REPORT-uniapp-apk-20261230.md`。
