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

### 10.1 待小乐确认图标预览（单列，确认前不发布下载页）

- **确认项**：新图标「青绿底白色心形微笑」视觉效果与品牌名搭配。请过目预览图后明确是否采用；确认前下载页 APK 与图标保持现状不动。
- **预览图（渲染）**：`docs/screenshots/ai-label-20261230/08-anban-icon-preview.png`（主视觉 512、96/64/48/32 多尺寸、圆角方形/圆形/方形及深浅底对比）。
- **可编辑源文件**：`docs/design/anban-icon.svg`（512×512 矢量，青绿渐变 `#0F766E → #14B8A6`、白色心形、心形内青绿镂空双眼与微笑弧），可直接在浏览器 / Figma / Illustrator / Inkscape 打开编辑；`docs/design/anban-icon-preview.html` 为可编辑预览页；`deploy/render-anban-icon.mjs` 为渲染脚本，`node deploy/render-anban-icon.mjs` 可重出 PNG 与 Android 各密度图标。
- **导出 PNG**：`docs/design/anban-icon-512.png`、`docs/design/anban-icon-192.png`；Android 各密度 `mipmap-*dpi/ic_launcher.png` 已由该源生成。
- **红线执行证据**：`deploy/sync-anban-site.sh` 仅同步 `site / h5 / shared / design`，未触碰 `download/` 目录。部署前后公网下载页 HTML SHA-256 均为 `8c9799c1dc6cb49fb4f449ab9f5bf8ca9f88419855789de8dfb6fda303b5fa49`；公网 APK（`/download/eldercare-robot-2.0.0.apk`）SHA-256 均为 `a23f548b147b2e7f31089ab7820b874798ceaece755a7cb0c7b4bb47c11403dd`、大小 `18,512,020` 字节、`2.0.0`（versionCode 2），HTTP 200 且三方一致。

### 10.2 三端换名一致：App 名「安伴」，副标题「智慧养老服务」

| 端 | 改动位置 | 落点 |
|---|---|---|
| Android | `android-robot/app/src/main/res/values/strings.xml`、`AndroidManifest.xml`、`ui/HomeScreen.kt`、`deploy/capture-android-saas-preview.mjs` | 桌面名 `app_name=安伴`、新增 `app_subtitle=智慧养老服务`；首页标题「安伴」+ 副标题「智慧养老服务」+ 白色心形标识；`android:icon`/`roundIcon` 指向新 `mipmap/ic_launcher`；渲染预览稿同步 |
| H5 | `frontend-uniapp/index.html`、`src/i18n/index.ts`、`src/pages/index/index.vue`、`src/static/anban-icon.png` | 页面标题「安伴 · 智慧养老服务」；导航与首页 Hero 中英双语同步（Anban / Smart Elder Care Service）；Hero 新增新图标 + 「安伴」+「智慧养老服务」品牌区 |
| 官网 | `deploy/www/site/index.html`、`site.css` | `<title>`、meta description、body 标题、顶部 brand（新图标 + 安伴 / 智慧养老服务两行）、Hero 徽标、岗位要求段与页脚全部同步；英文态同步 Anban / Smart Elder Care Service |

### 10.3 本地 Android 重打包验证（未替换下载页）

- 命令：`ANDROID_HOME="$HOME/eldercare-saas-prototype/.runtime/android-sdk" ./gradlew :app:assembleDebug --no-daemon` → `BUILD SUCCESSFUL in 26s`。
- 本地 APK：`android-robot/app/build/outputs/apk/debug/app-debug.apk`
  - 版本：`2.0.0`（versionCode 2，包名 `com.eldercare.robot`）
  - 大小：`18,934,722` 字节
  - SHA-256：`71563e3d5680291da6ff839019540f61682da38e48182a577cf72d1446a5c344`
- `aapt2 dump badging` 校验：`application-label:'安伴'`，图标资源为新 `ic_launcher`；该 APK 仅用于本地验收，**未上传、未替换下载页现有 APK**。
- H5 `npm run build:h5` 构建通过。

### 10.4 本轮部署与公网复测证据

- 部署脚本：`deploy/sync-anban-site.sh`（红线保护，不覆盖 `download/`）。
- 公网 200：`/`、`/app/`、`/robot/`、`/iot/`、`/download/`、`/admin/`、`/api/system/health`；新增 `/design/anban-icon.svg`、`/design/anban-icon-512.png`、`/design/anban-icon-192.png`、`/design/anban-icon-preview.html`、`/app/static/anban-icon.png` 全部 200。
- served 内容：官网 homepage 含「安伴 · 智慧养老服务」，H5 JS 产物含「安伴」，「AI 语音助手」「AI 生成说明」均保留；AI 语音查血压与 AI 健康摘要真实接口复测均 HTTP 200（详见 `docs/ai-label-public-evidence.txt`）。
- 截图复现：`node deploy/render-anban-icon.mjs`、`node deploy/capture-android-saas-preview.mjs`、`node deploy/capture-anban-screenshots.mjs`、`node deploy/capture-ai-label-screenshots.mjs`。

### 10.5 本轮红线与积分

- 模型全程保持 Hy4.1 flash new 0.03x，未切换更高费率、未绑卡、未自行加码；未触发频控或上限提示。WorkBuddy 界面显示的已消耗积分无法从工具侧读取，不臆测具体数字；本轮无付费生成能力调用。
- 未读取浏览器 Cookie、钥匙串、密码管理器或任何凭证存储；2 个未跟踪 `.miora` 文件未动、未提交、未删除。
- 诚实边界：Android 截图为按 Compose/Material3 视觉令牌渲染（本机无 Android 系统镜像与 AVD），图标预览为矢量渲染；下载页仍展示旧名「智慧养老助老机器人」与旧 APK，待小乐确认图标预览后再统一发布。
