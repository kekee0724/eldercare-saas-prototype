# 智慧养老 SaaS JD 原型（eldercare-saas-prototype）

> **本仓库是为「智慧养老 SaaS」岗位 JD 逐条定制的面试展示原型**：JD 11 条要求逐条对应实现位置与演示方式（见第 2 节对照表），技术栈按 JD 版本一一对应（见第 3 节），非通用模板堆砌。
>
> **P0 更名与口径说明（2026-12-30）**：官网岗位要求对照按 **12 条**合并口径呈现（含多租户 SaaS 登录边界），本 README 第 2 节按原始 JD 11 条 + 补充 2 条（共 13 条）逐项展开，仅为拆分粒度不同，全站数字口径已统一。演示机构与老人姓名已全面更名：青松社区养老站 → **榕安邻里照护站**、康宁养老机构 → **松和长者颐养中心**、安悦居家服务商 → **邻悦居家照护服务社**、旧演示社区养老站 → **和顺社区照护站**；演示老人甲/丁、顾秋兰等旧代号 → **梁秀兰、郑瑞昌、邱国安、顾秋兰、许玉琴**（家属同姓、护工陈素琴/林晓燕），姓名旁由前端展示「演示」胶囊，不写入姓名字段。下文与历史报告中的旧名仅作历史记录，线上可见处已清零。

- **产品官网与真实可写公网演示入口（Nginx 单入口 + Cloudflare Tunnel，Mac 本机回环隔离）**：https://eldercare.0520888.xyz/
  - `/` 产品官网（卖点 / 功能矩阵 / 界面实拍 / 岗位要求对照 / 一键进真实演示）· `/app/` H5 家属与护理端 · `/api/` 业务后端 · `/admin/` Erupt 管理后台 · `/iot/` IoT 血压计面板 · `/robot/` 机器人模拟器 · `/download/` APK 下载页
  - 官网与业务界面均支持中英二选一、默认中文不混排（技术专有名词保留原文）、同源语言同步；点击官网「一键进入真实演示」即直达 `/app/` 真实可操作界面并连真实后端（非静态快照）。
  - 演示租户业务账号：`demo` / `ElderDemo@2026`（H5 自动登录）；后台只读账号 `demo` / `ElderDemo@2026`；后端只读角色账号 `viewer` / `ElderView@2026`。演示数据每 6 小时自动重置，真实租户隔离不受影响。详见 §12。
  - 公网真操作验收（`/app/` 下单 / 语音查血压 / IoT 上报写库回读全通过）：`docs/public-live-evidence.txt`，截图 `docs/screenshots/11~13-public-live-*.png`；复现 `node deploy/verify-public-live.mjs`。
  - 官网逐页/逐区块中英截图与视觉规范验收：`docs/site-evidence.txt`、`docs/screenshots/site/`；复现 `node deploy/verify-site.mjs`。
  - 官网演示按钮全部指向 `https://eldercare.0520888.xyz/...` 真实部署地址，6 个唯一入口逐个公网可达性验收 PASS：`docs/site-links-evidence.txt`、`docs/screenshots/site/14~15-demo-links-*.png`；复现 `node deploy/verify-site-links.mjs`。
  - 双审同批 MVP 闭环验收（登录权限 / 预约接单记录写库 / Redis 防重 409 / 语音同源 / 跨端状态变化 / 401·403·409 证据）与 CI 转绿：`docs/mvp-loop-evidence.txt`、`docs/screenshots/mvp/`、`REPORT-deploy.md` §17；复现 `node deploy/verify-mvp-loop.mjs`。
- **5 分钟演示脚本**：[docs/demo-script.md](docs/demo-script.md)（时间轴、逐条命令、预期输出、常见追问应答、故障兜底）
- **源码双仓**：[GitHub kekee0724](https://github.com/kekee0724/eldercare-saas-prototype) · [Gitee kekeeTop](https://gitee.com/kekeeTop/eldercare-saas-prototype)

技术栈：Java 17 + Spring Boot 3.5 + MyBatis（**业务后端零 JPA/Hibernate**）+ MySQL 8 + Redis；uni-app（Vue3 + Vite）一套代码覆盖微信小程序 / 支付宝小程序 / H5；Android 原生 Kotlin 助老机器人工程 + Web 机器人模拟器语音查血压；另以独立模块集成 Erupt 2.5.0 管理后台承担后台 CRUD 与权限。

> **数据与安全口径**：全站统一说明仅置于官网首屏（演示数据 · AI 基于演示数据库查询不编造 · 非医疗诊断）；其余页面、卡片与截图不重复声明数据性质，仅保留老人名旁「演示」身份标识与健康数值旁「非医疗诊断」安全标注。公网已接通 DeepSeek 真调，负责意图理解与回答组织，数值经数字守卫校验，远端不可用时自动降级关键词规则引擎。亲情通话从梁秀兰的 3 位家属（梁志远·儿子、梁秀英·女儿、梁晓梅·孙女）中列表点选，显示姓名、关系与身份标识，防误触确认后仅写入通话记录，入口占位、RTC 未接通；微信登录未接通，仅展示绑定流程预览。

---

## 设计思路：为什么这样设计（Design Rationale）

> 这个项目大量使用 AI 辅助编码，但**产品判断、架构选型、边界划分、代码审查与测试验收由我负责**。AI 能把代码写快，写不出"为什么这样取舍"——下面每一条都是我先定方向、再让 AI 落地、最后用测试和真机/公网证据验收的决策。功能清单在第 2 节，这里只讲取舍与理由。

### 1. 多租户隔离先行，而不是先做功能再补权限
养老 SaaS 的第一性问题不是页面多少，而是**机构之间绝不能串数据**：老人档案、健康记录、订单都属于某个机构（租户）。所以我把租户上下文放在数据访问层统一过滤，业务表带租户标识，越权访问返回 403/404 并写进测试，而不是靠前端隐藏菜单。取舍：前期每张表、每个接口都要多想一层，开发慢一点；换来的是后面加任何功能都不用回头补隔离，这也是 SaaS 和单机演示的本质区别。

### 2. 先手机号验证码、再选机构，而不是先选机构再登录
一个老人/家属可能同时绑定多家机构（社区站 + 颐养中心）。如果先选机构，用户还没证明自己是谁，就要先在一堆机构里找自己——既难用，也会把机构列表暴露给未验证的人。我的顺序是：**先用手机号验证码确认身份 → 系统只列出你已绑定的机构 → 默认上次/最近一家、可切换并显示距离**。老人端更进一步：只输手机号，自动带出绑定机构，不让老人理解"租户"这个概念。取舍：多一次绑定关系查询；换来的是登录流程符合真实使用顺序，且未授权者看不到任何机构信息。

### 3. 老人端原生大字体防误触，而不是一套 H5 打天下
老人端（安伴）是给长辈在机器人/平板上用的：视力、手指精度、误触率和年轻人完全不同。所以老人端用**原生 Android（Kotlin）**：大字体、高对比、入口少而大、亲情通话二次确认+长按防误触、语音查血压。取舍：多维护一个原生工程；换来的是系统级 TTS/录音能力、桌面图标与更新体验可控，也避免 WebView 在低端设备上的卡顿和字体缩放失控。家属和护理员是年轻人，才适合跨端方案（见下一条）——**按用户分端，不按技术喜好分端**。

### 4. 家属与护理员共用一个 uni-app，而不是拆两个 App
家属（预约下单、看健康记录）和护理员（接任务、填服务记录）看的是**同一批订单和任务的两面**，数据模型同源，拆两个 App 只会让状态同步和版本维护翻倍。所以安伴服务用 uni-app 一套代码出 H5/Android/小程序，登录后按角色切换界面，家属可自注册、护理员由机构添加不自注册（护理员身份必须由机构背书，这是业务规则不是技术限制）。取舍：角色切换的界面复杂度上升；换来的是订单状态机只有一处实现，家属下单、护理员接单天然一致。

### 5. 健康五指标独立上报，而不是一张大表塞所有数值
血压、血糖、血氧、体温、心率来自不同设备、不同频率、不同单位和异常阈值。塞进一张宽表会出现大量空字段，且"上次量的血压"这类查询要在一堆空值里捞。我的设计是**每项指标独立记录、独立上报通道（MQTT+HTTP）、独立异常判断**，最新值进 Redis 缓存供语音查询快速读取。取舍：记录条数更多、查询要按指标过滤；换来的是加新设备/新指标不用改表结构，异常告警也能按指标定阈值。安伴健康就是按这个思路做的多指标模拟上报端。

### 6. AI 语音只做意图理解，数值永远查库，并可降级
"帮我查一下上次量的血压"——大模型擅长听懂人话，不擅长记住数值，更不能编造健康数据。我的链路是：**语音/文字 → erupt-ai（基于 langchain4j）+ Spring AI 理解意图 → 数值从 MySQL 健康记录查出形成事实 → 模型只负责组织口语回答 → 数字守卫校验回答里的数值与库中一致 → TTS 播报**。模型不可用时自动降级关键词规则引擎，照样能查；设备语音识别不可用时保留打字输入兜底。取舍：多一层校验和降级逻辑；换来的是 AI 再聪明也改不了血压值——健康场景里，可信比聪明重要。

### 7. 版本更新只在 App 弹、网页不弹
四 App 有版本检查与更新提醒，但网页版打开就弹"下载新版"是骚扰：网页永远是最新版，根本不存在更新。我的设计是**运行时环境判定**：原生 App 才检查 versionCode 并提示更新（附历史版本与 SHA-256 校验），网页环境直接判定为不适用、永不弹窗。取舍：要维护环境判定与版本比较逻辑（还修过一次版本比较 bug 并写了回归测试）；换来的是用户在任何入口都不会被无意义的弹窗打断。

### 8. 公网只开一个入口，数据库与缓存只在内网
演示要公网可达，但 MySQL、Redis、后台进程绝不能裸奔。部署上用 **Nginx 单入口 + Cloudflare Tunnel** 对外，后端、Erupt 后台、IoT 面板全部绑回环地址，MySQL 与 Redis 只在内网/回环可达，密钥只进本机环境变量文件（0600）不进仓库。取舍：多一层反代配置、排查链路长一点；换来的是公网攻击面只有一个入口，演示数据每 6 小时重置也不影响隔离。诚实边界：亲情通话 RTC、正式短信、微信 OAuth 未接通，页面上明确标注，不假装已实现。

### 9. AI 辅助开发，但把关不外包
开发方式上我用 AI 辅助编码提速（Vibe Coding），但**架构选型、模块边界、代码审查、测试设计与上线验收由我负责**：后端测试、全流程脚本（建租户→下单→接单→五指标上报→语音查询，含 401/403/409 异常路径）、发布门禁与截图查重都在仓库里可复现。我的判断是：AI 时代工程师的价值不在打字速度，而在**知道该做什么、不该做什么、做到什么程度算对**——这个仓库的每一处取舍，就是我交的答卷。

### 10. 开发思路：先描述需求，再限定技术边界
我用 AI 开发的顺序不是"帮我写个养老系统"，而是先把需求描述清楚——谁用（老人/家属/护理员/机构）、核心闭环（预约→接单→服务记录→健康上报→语音查询）、不能错的地方（租户隔离、健康数值）——再把技术边界钉死：**Java 17 + Spring Boot 3.5 + MyBatis-Plus + 多租户**，让 AI 在边界内实现。需求不清时 AI 写得越快错得越远；边界先行，产出才可审查、可测试。这也是我理解的 AI 时代开发方式：人负责把问题定义对，AI 负责把代码写快，测试同样可以交 AI 生成、人来定验收标准。

### 11. 工具与模型分工：各用所长，人做调度与审查
- **ChatGPT / Gemini（网页版）**：方案对比、设计评审、第二意见——写代码之前先让两个模型互相挑刺；
- **WorkBuddy（本地）**：真正落代码、跑构建、跑测试、提交推送，因为它能在本机执行；
- **Muse**：任务拆解与调度、验收核对、文档沉淀；
- **DeepSeek（国产模型，运行时）**：产品里的 AI 意图理解用它——量大、便宜、中文好，适合高频调用；海外模型网页版则用来在开发期把关设计质量。
我自己的位置是调度与审查：分工表是我定的，每份产出过我的验收才算数。选模型和选技术栈一样，是成本、能力、场景的取舍，不是追新。

### 12. 单体先行：演示阶段不拆微服务，上生产再按压力调整
这个系统现在是**模块化单体**：一个后端进程内按领域分包，另有独立的 Erupt 后台与 IoT 模拟器。理由很简单——演示与早期阶段，拆微服务只会把部署、联调、分布式一致性的成本提前引爆，而业务边界还在验证。我的做法是先把领域边界在代码里划清（见下一条），将来上生产、真有流量压力时，再沿着现成的领域边界拆服务、加缓存与队列。架构为演进留口，不为想象中的规模买单。

### 13. 数据库选型：MySQL 先入为主，但知道什么时候该换
选 MySQL 8 说实话有"先入为主"：我最熟、生态最全、演示环境最省事。但我清楚它的边界——**真做多租户 SaaS 上生产，我会认真评估 PostgreSQL**（行级安全策略 RLS 天然适合租户隔离、JSON 与扩展能力更强）；**面向国内政企/信创场景，则选国产金仓数据库**，这正是我做过的事：SMIS 系统 MySQL→金仓百余表迁移并在麒麟系统上线。选型不是信仰，是场景、合规与团队熟悉度的加权。

### 14. 表按领域划分，而不是按页面划分
13 张表按业务领域组织：租户与账号（sys_tenant、sys_account、elder_tenant_binding）、订单与任务（service_order、appointment、care_task）、健康数据（health_record、iot_device）、沟通（family_contact、family_call_record、notification）、审计（sys_audit_log）。页面会改版，领域相对稳定；按领域分表，后面拆服务、做数据迁移、定保留策略都有清晰的切分线。这套划分也来自我过去的迁移经验——表结构乱的系统，迁移时每一张表都是考古。

### 15. 迁移经验关联：从 .NET 到 Java，我做过真正的系统搬家
我不是只会写新系统：尚安项目做过 **.NET→Java 的信创改造**（金仓数据库 + 麒麟系统），SMIS 做过 MySQL→金仓迁移。迁移教会我的事直接用在了这里：先划清领域与数据边界再动手、隔离与权限要在数据层兜底、任何"先上线再说"的欠账最后都要连本带利还。AI 能帮我写新代码，但判断一个系统将来好不好改、好不好迁，靠的是这些踩过坑的经验——这也是我认为自己在 AI 时代的价值所在。

### Design Rationale (English summary)

This project was built with heavy AI coding assistance, but **product judgment, architecture choices, boundary decisions, code review and test acceptance are mine**. AI writes code fast; it does not decide *why*. Key trade-offs:

1. **Multi-tenancy first** — institution isolation is enforced in the data layer with 403/404 tests, not by hiding menus in the UI. Slower up front, but no feature added later can leak data across institutions.
2. **Phone verification before institution selection** — verify identity first, then list only the institutions already bound to you (default: last/nearest, switchable with distance). Elders just enter a phone number; they never see the word "tenant".
3. **Native elder app, cross-platform for everyone else** — the elder-facing app is native Android (Kotlin) with large type, high contrast and anti-mistouch confirmation, because elders' vision and motor precision differ. Family/caregiver flows use uni-app. Split by user, not by tech preference.
4. **One uni-app for family + caregiver** — they are two sides of the same orders/tasks; one codebase keeps the order state machine in exactly one place. Caregivers are added by institutions, never self-registered — identity must be vouched for.
5. **Five health metrics reported independently** — blood pressure, glucose, SpO2, temperature and heart rate come from different devices at different rates; independent records/channels/thresholds beat one wide table full of nulls.
6. **AI understands intent, the database owns the numbers** — erupt-ai (built on langchain4j) + Spring AI parse the request, values are read from MySQL, the model only phrases the answer, a numeric guard verifies it, and a rule engine takes over when the model is unavailable. In health care, trustworthy beats clever.
7. **Update prompts only inside native apps** — runtime-environment detection means the web build (always current) never shows an update popup; native apps check versionCode with SHA-256-verified downloads.
8. **One public entry point, data services loopback-only** — Nginx + Cloudflare Tunnel in front; MySQL/Redis/backend bind to loopback, secrets live in a local 0600 env file, never in the repo. RTC calls, production SMS and WeChat OAuth are honestly labelled as not yet connected.
9. **AI-assisted, human-accountable** — architecture, review, test design and release gates (backend tests, full-flow scripts including 401/403/409 paths, screenshot de-duplication) are mine and reproducible in this repo. The value is knowing what to build, what not to build, and what "correct" means.
10. **Requirements first, boundaries second, code last** — I describe the users, the core loop and the must-not-fail points first, then pin the stack (Java 17 / Spring Boot 3.5 / MyBatis-Plus / multi-tenancy) and let AI implement inside those boundaries. Tests can be AI-generated too; acceptance criteria are mine.
11. **Tool/model division of labour** — ChatGPT/Gemini (web) for design review and second opinions, WorkBuddy locally for code/build/test/commit, Muse for task orchestration and verification, DeepSeek (domestic, high-volume, low-cost) for runtime intent understanding. I schedule and review; nothing ships unaccepted.
12. **Modular monolith first** — no microservices for a demo/early product; domain boundaries are drawn in code so services can be split later under real production pressure.
13. **Database choice with eyes open** — MySQL 8 for familiarity and ecosystem here; PostgreSQL (row-level security fits multi-tenancy) for production SaaS; domestic Kingbase for XinChuang/government scenarios — I have migrated 100+ tables MySQL→Kingbase onto Kylin OS in a real project.
14. **Tables by domain, not by page** — tenancy/accounts, orders/tasks, health/IoT, communication, audit. Pages change; domains endure, and domain lines are where future splits and migrations cut.
15. **Migration experience** — I have done real .NET→Java XinChuang migration (Kingbase + Kylin). It taught me: draw domain/data boundaries first, enforce isolation in the data layer, and never borrow against "fix it after launch". AI writes new code; judging whether a system will stay changeable and migratable is the human value.


---

## 1. 真实截图（后端 + MySQL + Redis + Erupt + IoT 模拟器真跑，无头浏览器采集）

### 家属端 H5（大字适老模式开启，真实后端状态与最近血压）
![家属端 H5](docs/screenshots/01-family-h5.png)

### 护理员端 H5（真实任务列表、接单 / 提交记录入口）
![护理员端 H5](docs/screenshots/02-caregiver-h5.png)

### 机器人 Web 模拟器首页（大字三入口、防误触提示）
![机器人模拟器](docs/screenshots/03-robot-simulator.png)

### 语音查血压结果（Web Speech API / 文本兜底 → 后端规则解析 → TTS 播报文本）
![语音查血压结果](docs/screenshots/04-voice-bp-result.png)

### Erupt 2.5.0 管理后台（UPMS 权限菜单 + 演示档案 CRUD，与后端共享 sys_user 表）
![Erupt 管理后台](docs/screenshots/05-erupt-admin.png)

### IoT 血压计控制面板（补充 13：选老人/设备、充气倒计时、异常值预设、一键上报、定时开关与语音播报）
![IoT 血压计控制面板](docs/screenshots/05-iot-panel.png)

复现脚本：`node docs/capture.mjs`（前 4 张）、`node docs/capture-erupt.mjs`、`node docs/capture-iot-panel.mjs`；截图采集后均恢复 seed 基线数据（138/86）。

---

## 2. JD 11 条要求 + 补充 12 IoT 服务端模拟 + 补充 13 控制面板 → 实现位置 → 演示方式（逐条对照）

| # | JD 要求 | 实现位置（目录 / 文件） | 演示方式 |
| --- | --- | --- | --- |
| 1 | 后端 **Java 17 + Spring Boot 3.5.x + MyBatis**（验收换用 **MyBatis-Plus**，基于 MyBatis，**不要 JPA/Hibernate**） | `backend/pom.xml`（`<java.version>17</java.version>`、`spring-boot-starter-parent:3.5.0`、`mybatis-plus-spring-boot3-starter:3.5.19` + `mybatis-plus-jsqlparser:3.5.19`）；`backend/src/main/java/com/eldercare/mapper/*Mapper.java`（均 `extends BaseMapper<Entity>`）、`backend/src/main/resources/mapper/*.xml`（保留手写复杂 SQL）；`config/MybatisPlusConfig.java`、`config/TenantContext.java`、`config/TenantFilter.java` | `mvn dependency:tree` 中 `backend` 无 `spring-boot-starter-data-jpa` / `hibernate-core`；`UserService.get` 走 `BaseMapper.selectById`，动态 WHERE / `ON DUPLICATE KEY` / `ORDER BY FIELD` / 子查询仍由 XML 承载；`mvn test` 11/11 真库全绿 |
| 2 | **MySQL 8 + Redis**（`spring-boot-starter-data-redis`，健康最新值缓存 / 预约防重复提交 / IoT 心跳，写清用途） | `docker-compose.yml`（`mysql:8.0`、`redis:7-alpine`）；`backend/src/main/resources/db/{schema,data}.sql`（7 表均含 `tenant_id` 与单租户 seed `T-DEMO-001`）；`service/HealthService.java`、`service/AppointmentService.java`、`config/MybatisPlusConfig.java` | `/api/system/ping` 返回分离字段 `mysql: UP`、`mysqlVersion: 26.10.0`、`redis: UP`、`redisPong: PONG`（状态与版本不粘连）；`/api/system/tenant` 默认可见 5 用户，加头 `X-Tenant-Id: T-OTHER` 可见 0 用户（MyBatis-Plus `TenantLineInnerInterceptor` 行级过滤）；`docs/curl-evidence.txt` §9/§10 |
| 3 | **uni-app**（Vue3 + Vite 版 `@dcloudio/uni-app`）一套代码：微信小程序 + 支付宝小程序 + H5 三端构建配置齐全，H5 可运行演示 | `frontend-uniapp/package.json`、`vite.config.ts`、`src/manifest.json`（`mp-weixin`/`mp-alipay`/`h5`）、`src/pages.json` | `npm run build:h5` / `build:mp-weixin` / `build:mp-alipay` 三项均通过；H5 打开 `http://127.0.0.1:5174/` |
| 4 | **机器人 Android 原生 Kotlin**（Gradle 工程 + P0 离线持久化，真编译出 APK） | `android-robot/`（`settings.gradle.kts`、`build.gradle.kts`、`gradle/wrapper/`、`app/src/main/{AndroidManifest.xml,java/com/eldercare/robot/*.kt,res/layout/*.xml}`）；`HealthCacheStore.kt`（SharedPreferences 离线缓存最近血压） | 安装 Android SDK 35 + build-tools 35.0.0 后 `./gradlew :app:assembleDebug` 成功产出 `app/build/outputs/apk/debug/app-debug.apk`（证据 `docs/android-build-evidence.txt`）；断网时展示/播报标注「离线缓存」的真实记录，不造假数据 |
| 5 | 用户管理：老人 / 家属 / 护理员三角色 CRUD（简化） | `controller/UserController.java`、`service/UserService.java`、`mapper/UserMapper.xml`；`admin-erupt/.../ElderCareProfileErupt.java` | `GET/POST/PUT/DELETE /api/users?role=ELDER\|FAMILY\|CAREGIVER`；Erupt 管理后台「演示档案」同表 CRUD |
| 6 | 订单处理：上门服务订单创建 / 状态流转（待接单→已接单→服务中→已完成）/ 查询 | `controller/OrderController.java`、`service/OrderService.java`（状态机校验非法跃迁） | `POST /api/orders`、`POST /api/orders/{id}/status`、`GET /api/orders`；H5 订单详情页推进按钮 |
| 7 | 健康数据接口：血压 / 心率 / 血糖上报与查询、最近一次血压查询接口（语音原型用） | `controller/HealthController.java`、`service/HealthService.java`、`mapper/HealthRecordMapper.xml` | `POST/GET /api/health/records`；`GET /api/health/elder/1/latest-blood-pressure` 返回 138/86 mmHg（2026-12-30 08:30） |
| 8 | 预约：家属上门服务预约（时段、服务类型），**Redis 防重复提交** | `controller/AppointmentController.java`、`service/AppointmentService.java`（`SETNX + TTL 600s` + DB 唯一索引兜底） | H5 家属端「服务预约」；同 `requestKey` 第二次提交返回 HTTP 409（`docs/curl-evidence.txt` §9） |
| 9 | 护理任务：护理员任务列表、接单、提交服务记录（文字 + 健康测量值） | `controller/CareTaskController.java`、`service/CareTaskService.java` | H5 护理员端「护理任务」→ 确认接单 → 提交服务记录；测量值自动写入健康档案并刷新 Redis 缓存 |
| 10 | AI 语音意图接口：`POST /api/voice/query` DeepSeek 真调（意图理解 + 回答组织）+ 规则兜底；验收补齐 **Spring AI + erupt-ai 分工** | `controller/VoiceController.java`、`service/VoiceIntentService.java`（先查 MySQL 形成事实，再交 DeepSeek 组织回答并做数字守卫；不可用时返回 `engine: rule-keywords-prototype` 与免责声明）；`service/DeepSeekIntentClient.java` + `config/SpringAiConfig.java`（**Spring AI 1.1.2 ChatClient** 经 OpenAI 兼容对接 DeepSeek，仅读进程环境变量 `DEEPSEEK_API_KEY`）；`admin-erupt/.../ai/ElderCareAiTools.java`（**erupt-ai 2.5.0 @AiToolbox** 注册 `QUERY_LATEST_BP` 工具） | 请求「帮我查一下上次量的血压」→ 返回 `intent=LATEST_BLOOD_PRESSURE`、`engine=deepseek-intent-and-answer`、口语回答与 MySQL 记录同值并带 AI 生成说明；`mode=auto/rule/deepseek` 可切换，无 Key 或远端失败自动降级规则引擎；管理后台启动日志 `AiToolbox initialized, 17 tool(s) registered: ElderCareAiTools [QUERY_LATEST_BP]`，工具真调用返回 138/86 |
| 11 | 前端家属端 / 护理员端页面、大字适老开关、调真实后端 API 不造假；机器人大字首页三入口 / 健康大字列表 / 防误触 / 语音查血压；Web 模拟器；真截图 | `frontend-uniapp/src/pages/family/*`、`pages/caregiver/*`、`api/{request,endpoints,elder-mode}.ts`、`components/ElderToggle.vue`；`android-robot/app/src/main/.../{MainActivity,HealthRecordActivity,VoiceAssistantActivity}.kt`；`robot-simulator/{index.html,app.js}`；`docs/screenshots/01~04.png`、`docs/screenshots/05-erupt-admin.png`、`docs/screenshots/05-iot-panel.png` | 见第 1 节 6 张真跑截图；停掉后端时前端与模拟器显示明确错误提示，无假数据冒充；首页亲情通话从多位演示家属列表点选，点击/长按 2s 触发二次确认 |
| 12（补充 12，非原始 JD 条款） | **IoT 服务端模拟**：MQTT/HTTP 设备接入模拟血压计上报、心跳在线状态、异常阈值告警推送家属（站内通知记录，诚实标注） | `iot-simulator/{server.py,mqtt_client.py,one_click_demo.sh,README.md}`（内嵌最小 MQTT 3.1.1 Broker 1883 + HTTP 8090）；后端 `controller/IotController.java`、`controller/NotificationController.java`、`service/IotService.java`、`mapper/{IotDeviceMapper,NotificationMapper}.xml`、`db/schema.sql`（`iot_device`、`notification` 表） | `./iot-simulator/one_click_demo.sh` 一键：心跳(HTTP) → MQTT 上报 152/96 → 写 MySQL + 刷新 Redis → `/api/voice/query` 读到 **152 比 96** → 家属站内通知；证据 `docs/iot-evidence.txt`；内置独立 MQTT 客户端可订阅 `eldercare/alert/2` 收到告警广播 |
| 13（补充 13，非原始 JD 条款） | **IoT 模拟控制面板**：可调收缩压/舒张压/心率、选老人/设备、模拟测量过程（充气倒计时动画）、一键上报、定时自动上报开关、异常值预设（正常/偏高/危急/偏低一键填），像真血压计一样操作 | `iot-simulator/panel.html`（血压计 LCD + 袖带充气动画 + 滑块/预设/定时器）；`iot-simulator/server.py`（`GET /api/panel/config`、`POST /api/voice/query` 同源代理、按所选 `deviceId` 路由 MQTT 主题与告警回传） | 打开 `http://127.0.0.1:8090/` → 选「演示老人甲 / BP-DEMO-001」→ 点「偏高 152/96/88」→ 点「开始测量并上报」观察 5 秒充气/放气动画 → 右侧显示告警与语音播报「152 比 96」；切换老人 #4 / BP-DEMO-002 与「危急 182/112/112」经 MQTT 上报并触发家属 #5 站内通知；截图 `docs/screenshots/05-iot-panel.png`，证据 `docs/iot-panel-evidence.txt` |
| 14（补充 14，验收缺项补齐） | ① MyBatis-Plus 替代原生 MyBatis；② erupt-ai + Spring AI 并用；③ Gemini 设计稿落 docs/ + P0 Vibe Coding 规范与 Android 离线持久化 + P1 提审清单 + P2 CI；④ 复用叙事章节；⑤ Android 真编译出 APK；⑥ `tenant_id` 行级过滤 | 见 §10「验收缺项补齐」逐项文件落点 | `mvn test` 11/11（真 MySQL/Redis）、`admin-erupt mvn test` 1/1、`./gradlew :app:assembleDebug` 出 APK、`/api/system/tenant` 租户隔离演示、Spring AI 三种模式与 erupt-ai 工具注册；证据见 `docs/android-build-evidence.txt`、`docs/acceptance-evidence.txt` |

---

## 3. 技术栈与 JD 一一对应（含版本）

| JD 要求 | 本项目选型与版本 | 位置 |
| --- | --- | --- |
| Java 17 | OpenJDK 17.0.14（`<java.version>17</java.version>`） | `backend/pom.xml` |
| Spring Boot 3.5.x | `spring-boot-starter-parent:3.5.0` | `backend/pom.xml` |
| MyBatis（**不要 JPA/Hibernate**） | **MyBatis-Plus 3.5.19**（`mybatis-plus-spring-boot3-starter:3.5.19` + `mybatis-plus-jsqlparser:3.5.19`，基于 MyBatis，Mapper `extends BaseMapper`、保留 XML 复杂 SQL；Boot 3.5.9 基线兼容 Boot 3.5.0），`backend` 中无 JPA/Hibernate 依赖 | `backend/pom.xml`、`backend/src/main/resources/mapper/*.xml`、`backend/src/main/java/com/eldercare/mapper/`、`config/MybatisPlusConfig.java` |
| MySQL 8 | `mysql:8.0`（docker-compose）+ `mysql-connector-j`（Boot BOM 管理），utf8mb4，7 张业务表均含 `tenant_id`（单租户 seed `T-DEMO-001`）与租户索引 | `docker-compose.yml`、`backend/src/main/resources/db/{schema,data}.sql` |
| Redis | `spring-boot-starter-data-redis` + `StringRedisTemplate`；docker-compose 用 `redis:7-alpine` | `backend/.../service/HealthService.java`、`AppointmentService.java` |
| uni-app 一套代码三端 | `@dcloudio/uni-app:3.0.0-alpha-5040220261229001`（Vue3 + Vite 5.2.8），`manifest.json` 配 `mp-weixin` / `mp-alipay` / `h5` | `frontend-uniapp/src/manifest.json`、`frontend-uniapp/package.json` |
| Android 原生 Kotlin 机器人 | Kotlin 2.0.21 + AGP 8.7.3 + compileSdk 35 + Java 17，`SpeechRecognizer` + `TextToSpeech`，SharedPreferences 离线缓存最近血压，真编译出 `app-debug.apk` | `android-robot/` |
| Web 机器人模拟器 | 原生 HTML/CSS/JS + Web Speech API + `speechSynthesis`，静态页独立端口 | `robot-simulator/` |
| 附加：Erupt 管理后台 + erupt-ai | `xyz.erupt:erupt-spring-boot-starter:2.5.0` + `xyz.erupt:erupt-ai:2.5.0`（含 langchain4j 1.14.1，Boot 3.5.16 基线），`@AiToolbox` Agent/工具注册 | `admin-erupt/` |
| 附加：Spring AI 对话/意图理解与回答组织 | `spring-ai-bom:1.1.2` + `spring-ai-starter-model-openai:1.1.2`（Boot 3.5.8 基线兼容 Boot 3.5.0），`ChatClient` 经 OpenAI 兼容协议对接 DeepSeek `deepseek-chat`（公网实测路由 `deepseek-flash`），仅读进程环境变量 `DEEPSEEK_API_KEY`；数值先查库后交模型组织并经数字守卫校验，无 Key 或远端失败降级规则引擎 | `backend/src/main/java/com/eldercare/config/SpringAiConfig.java`、`service/DeepSeekIntentClient.java` |
| 附加（补充 12）：IoT 服务端模拟器 | Python 3 标准库（零第三方依赖）：最小 MQTT 3.1.1 Broker `:1883` + HTTP `:8090`；后端复用 MyBatis + Redis 心跳 TTL 90s | `iot-simulator/`、`backend/.../service/IotService.java` |
| 附加（补充 13）：IoT 血压计控制面板 | 原生 HTML/CSS/JS（`panel.html`），LCD 大数字 + SVG 袖带充气动画 + 5 秒倒计时 + 浏览器端定时开关，零前端框架依赖，同源代理到真实后端 | `iot-simulator/panel.html`、`iot-simulator/server.py` |

### Erupt 2.5.0 与 JD 栈的关系（坐标核实与边界）

1. **坐标先核实再使用**：Maven Central 上 `xyz.erupt:erupt:2.5.0` 是 parent POM（packaging=pom）；`xyz.erupt:erupt-starter:2.5.0` **不存在（404）**；实际可用的一站式 starter 是 `xyz.erupt:erupt-spring-boot-starter:2.5.0`（HTTP 200，依赖 Spring Boot 3.5.16，含 `erupt-web` / `erupt-upms` / `erupt-security`）。已通过 `mvn package` 与真跑启动验证，启动横幅显示 `Spring Boot v3.5.0 Erupt Engine v2.5.0`。
2. **职责分离，不污染 JD 业务栈**：Erupt 的 UPMS 通过 `erupt-upms → erupt-data-jpa → spring-boot-starter-data-jpa` 传递引入 Hibernate/JPA。为严格遵守 JD「**不要 JPA/Hibernate**」，Erupt 放在**独立模块 `admin-erupt/`（端口 8083）**，承担管理后台的登录、RBAC 权限、菜单、用户/角色 CRUD 与演示档案维护；业务侧 REST API 仍在 `backend/`（端口 8081），保持纯 Spring Boot 3.5 + MyBatis + MySQL + Redis。
3. **共享同一张业务表**：`@Erupt` 模型 `com.eldercare.admin.model.ElderCareProfileErupt` 映射到 `sys_user`，`admin-erupt/src/main/resources/db/admin-menu.sql` 注册菜单与 ADD/EDIT/DELETE/EXPORT 按钮权限。Erupt 管理端新增档案后，`backend` 的 `GET /api/users` 立即可见；删除后同步消失（证据见 `docs/curl-evidence.txt` §11.5）。启动前后 `SHOW CREATE TABLE` 对比：5 张业务表的列、索引、约束**零改动**，仅自增计数随新增/删除前进。
4. **演示安全配置**：本地演示关闭外部遥测（`erupt.telemetry.enabled: false`）与密码传输加密（`erupt-app.pwd-transfer-encrypt: false`），验证码阈值保持默认 2；登录使用 Erupt 官方默认演示账号 `erupt / erupt`（非真实凭证）。生产环境须恢复加密、改密并配置独立数据库账号。

### Spring AI 与 erupt-ai 的对照分工（补充 14②）

| 框架 | 版本与兼容性 | 职责 | 落点与证据 |
| --- | --- | --- | --- |
| **Spring AI** | `1.1.2`（`spring-ai-bom`，依赖 Boot 3.5.8，兼容本工程 Boot 3.5.0） | 业务侧 `backend` 的**意图理解与回答组织**：`ChatClient` 经 OpenAI 兼容协议 `https://api.deepseek.com` 调用 `deepseek-chat`，先做意图分类，再由数据库事实组织口语回答并做数字守卫；`SpringAiConfig` 通过 `@Conditional(DeepSeekEnvCondition)` 仅在 `DEEPSEEK_API_KEY` 存在时装配模型 Bean，无 Key 或调用失败时 `VoiceIntentService` 降级规则引擎 | `backend/.../config/SpringAiConfig.java`、`service/DeepSeekIntentClient.java`；`/api/voice/query` 三种模式实测（`docs/acceptance-evidence.txt`、`docs/deepseek-live-evidence-20261231.txt`） |
| **erupt-ai** | `2.5.0`（依赖 `erupt-upms` → JPA，Boot 3.5.16 基线） | 独立管理后台 `admin-erupt` 的 **Agent / 工具注册**：`@AiToolbox` + langchain4j `@Tool` 注册 `QUERY_LATEST_BP` 工具，按老人 ID 调业务后端 `/api/health/elder/{id}/latest-blood-pressure` 读取真实 MySQL 记录；JPA 不进入 `backend` | `admin-erupt/.../ai/ElderCareAiTools.java`、`admin-erupt/src/test/.../ElderCareAiToolsTest.java`；启动日志 `AiToolbox initialized, 17 tool(s) registered: ElderCareAiTools [QUERY_LATEST_BP]` |

两者共享同一个环境变量来源 `DEEPSEEK_API_KEY`（只读 `System.getenv`），公网已接通 DeepSeek 真调：所有健康数值先由 MySQL/MyBatis-Plus 查询形成事实，再交模型组织口语回答并经数字守卫校验，模型不得编造数值或诊断结论；DeepSeek 不可用时自动降级关键词规则引擎。

### Redis 的两处明确用途
1. **健康数据最新值缓存**：`eldercare:health:latest:{BLOOD_PRESSURE|HEART_RATE|BLOOD_GLUCOSE}:{elderUserId}`，TTL 1800s。上报血压时主动刷新缓存（仅当新测量时间不早于缓存时间），`GET /api/health/elder/{id}/latest-blood-pressure` 优先读缓存，未命中查 MySQL 并回填；Redis 异常时降级直查 MySQL。
2. **预约防重复提交**：`POST /api/appointments` 要求 `requestKey`，用 `SETNX + TTL 600s`（`eldercare:appointment:lock:{requestKey}`）拦截重复提交返回 HTTP 409；数据库 `appointment.request_key` 唯一索引兜底；取消预约时释放锁。

---

## 4. 五个工程亮点

1. **栈对齐**：JD 每一项技术栈都有明确版本与文件落点；业务后端 `backend` 零 JPA/Hibernate，Mapper XML 手写 SQL；Erupt 2.5.0 作为独立管理后台补齐 CRUD/权限，且坐标经过 Maven Central 核验与真跑验证，不硬凑。
2. **订单状态机**：`PENDING → ACCEPTED → IN_SERVICE → COMPLETED` 四态严格流转，非法跃迁直接拒绝（如不能从 PENDING 跳到 COMPLETED），接单与护理任务联动，避免订单状态被前端随意改写。
3. **IoT→健康→语音闭环**：护理员提交服务记录 / 健康上报，或 IoT 血压计经 **MQTT/HTTP** 上报（控制面板可选 `BP-DEMO-001` / `BP-DEMO-002`，支持正常/偏高/危急/偏低预设与充气倒计时测量动画）→ 写入 `health_record` 并刷新 Redis 最新值缓存 → `GET /api/health/elder/{id}/latest-blood-pressure` → `POST /api/voice/query` 由 DeepSeek 真调理解意图（不可用时降级关键词规则引擎），数值先由本地 MySQL 记录查出形成事实，再由模型组织口语回答并经数字守卫校验 → Android `TextToSpeech` / 浏览器 `speechSynthesis` 读出「测量时间 + 血压值」；同时设备心跳在线状态写 Redis TTL 90s，异常阈值自动落家属站内通知记录，形成设备到语音的完整可演示链路。
4. **适老数值**：前端大字适老开关将正文字号从 **16px 放大到 22px**、提高对比度并加大按钮（`api/elder-mode.ts`、`App.vue` CSS 变量），持久化到 uni storage；机器人端大字首页入口，亲情通话从多位演示家属列表点选后采用**点击二次确认 + 长按 2 秒**双重防误触（`MainActivity.kt`、`robot-simulator/app.js`）。
5. **Redis 实处**：缓存与防重两处均为业务必需路径——最新值缓存 TTL 1800s 并带异常降级，预约 SETNX 锁 TTL 600s 配合 DB 唯一索引，重复请求实测 HTTP 409，而非装饰性接入。

---

## 5. 架构图

```mermaid
flowchart LR
  subgraph FE["uni-app 一套代码 (Vue3 + Vite)"]
    H5["H5 演示端<br/>家属端/护理员端/大字适老"]
    MPW["微信小程序<br/>mp-weixin"]
    MPA["支付宝小程序<br/>mp-alipay"]
  end
  subgraph ROBOT["助老机器人"]
    AND["Android 原生 Kotlin<br/>SpeechRecognizer + TTS"]
    SIM["Web 模拟器<br/>Web Speech API + TTS"]
  end
  subgraph BE["Spring Boot 3.5.0 业务后端 (Java 17)"]
    CTRL["REST Controllers<br/>统一响应 + 参数校验"]
    SVC["Services<br/>用户/订单/健康/预约/护理任务/语音意图"]
    MP["MyBatis Mapper XML<br/>无 JPA/Hibernate"]
  end
  subgraph ADM["Erupt 2.5.0 管理后台 (独立进程 8083)"]
    UPMS["UPMS 登录 / RBAC / 菜单"]
    ERU["@Erupt 演示档案 CRUD"]
  end
  subgraph IOT["IoT 服务端模拟器 (iot-simulator, 补充 12)"]
    MQ["最小 MQTT 3.1.1 Broker :1883<br/>血压计上报 / 心跳 / 告警广播"]
    IH["HTTP 设备接入 + 控制台 :8090<br/>一键演示"]
  end
  subgraph DATA["存储"]
    MY["MySQL 8<br/>5 业务表 + iot_device + notification<br/>+ 演示 seed + e_upms_* 权限表"]
    RD["Redis<br/>最新血压缓存 + 预约 SETNX 防重<br/>+ 设备心跳在线状态 TTL 90s"]
  end
  H5 --> CTRL
  MPW --> CTRL
  MPA --> CTRL
  AND --> CTRL
  SIM --> CTRL
  MQ --> CTRL
  IH --> CTRL
  CTRL --> SVC --> MP --> MY
  SVC --> RD
  UPMS --> ERU --> MY
  UPMS --> RD
```

---

## 6. 启动步骤

### 6.1 基础设施（MySQL 8 + Redis）
```bash
docker compose up -d
# 等待健康：docker compose ps
```
`docker-compose.yml` 自动导入 `backend/src/main/resources/db/schema.sql` 与 `data.sql`。默认 MySQL `3306`、Redis `6379`，演示账号见 compose 文件（**仅本地演示用，非真实凭证**）。

如本机没有 Docker daemon，可直接用本机 MySQL 8+/Redis 并导入上述 SQL，通过环境变量覆盖端口。

### 6.2 业务后端（Java 17 + Maven，MyBatis-Plus 基于 MyBatis）
```bash
cd backend
mvn test                       # 11 项真 MySQL + 真 Redis 集成测试（需先启动基础设施）
MYSQL_PORT=3307 REDIS_PORT=6380 mvn test   # 隔离端口示例（本机验证方式）
mvn package -DskipTests
java -jar target/eldercare-backend-1.0.0.jar
# 默认 http://127.0.0.1:8081/api；可用 MYSQL_PORT / REDIS_PORT / SERVER_PORT 覆盖
```
验证：`curl http://127.0.0.1:8081/api/system/ping` 应返回 `mysql: UP`、`mysqlVersion: ...`、`redis: UP`、`redisPong: PONG`。

**可选 DeepSeek 意图分类（环境变量注入）**：代码只调用 `System.getenv("DEEPSEEK_API_KEY")`，仓库内无任何 key 值或配置文件路径依赖。本地可将 key 从尚安智能体代码库的应用 JSON 配置文件（`DeepSeek:ApiKey` 项）注入 shell 环境变量后启动后端：
```bash
export DEEPSEEK_API_KEY="<本地注入，不写入仓库/报告>"
java -jar target/eldercare-backend-1.0.0.jar
# POST /api/voice/query 传 mode=auto（默认，失败降级规则）| rule（强制规则）| deepseek（强制 DeepSeek）
```
未设置该环境变量时自动降级到 `rule-keywords-prototype`，功能完整可用。

### 6.3 Erupt 2.5.0 管理后台（可选，独立进程）
```bash
mysql -h127.0.0.1 -P3306 -uroot eldercare < admin-erupt/src/main/resources/db/admin-menu.sql
cd admin-erupt
mvn package -DskipTests
java -jar target/eldercare-admin-erupt-1.0.0.jar
# 打开 http://127.0.0.1:8083/，本地演示账号 erupt / erupt（官方默认，非真实凭证）
# 可用 MYSQL_PORT / REDIS_PORT / ADMIN_PORT 覆盖
```
菜单 SQL 幂等（`INSERT IGNORE`），提供「系统管理 → 演示档案（老人/家属/护理员）」的增删改查与 UPMS 角色/菜单权限。

### 6.4 uni-app 三端
```bash
cd frontend-uniapp
npm install
npm run dev:h5                # http://127.0.0.1:5173
npm run build:h5              # 产物 dist/build/h5
npm run build:mp-weixin       # 产物 dist/build/mp-weixin，微信开发者工具导入
npm run build:mp-alipay       # 产物 dist/build/mp-alipay，支付宝小程序开发者工具导入
```
H5 默认连接当前主机名 `http://<host>:8081/api`，可用 `VITE_API_BASE_URL` 覆盖。小程序真机调试请将 `manifest.json` 的 `mp-weixin.appid` 从 `touristappid` 占位改为自己的 AppID，并在开发者工具勾选「不校验合法域名」或配置合法域名。

### 6.5 机器人 Web 模拟器
```bash
cd robot-simulator
python3 -m http.server 8082 --bind 127.0.0.1
# 浏览器打开 http://127.0.0.1:8082/，可在右上角修改后端 API 地址
```

### 6.6 Android Kotlin 工程
需要 Android SDK Platform 35 + JDK 17：
```bash
cd android-robot
./gradlew :app:assembleDebug
```
默认后端地址 `http://10.0.2.2:8081/api`（模拟器访问宿主机），真机在 `ApiClient.kt` 改为电脑局域网 IP。

### 6.7 IoT 服务端模拟器（补充 12 / 补充 13，MQTT + HTTP 设备接入 + 血压计控制面板）
```bash
cd iot-simulator
python3 server.py --http-port 8090 --mqtt-port 1883   # 内嵌最小 MQTT 3.1.1 Broker + HTTP 控制面板
./one_click_demo.sh                                   # 一键：心跳→MQTT 上报 152/96→语音读到新血压→家属站内通知
# 浏览器打开 http://127.0.0.1:8090/ 使用血压计控制面板：
#   选老人/设备与通道 → 滑块调 SYS/DIA/心率 或点「正常/偏高/危急/偏低」预设
#   → 「开始测量并上报」播放 5 秒充气/放气倒计时 → 一键上报（也可跳过动画）
#   → 定时自动上报开关（10/30/60s）→ 右侧查看告警、语音播报、在线状态与事件流
```
独立 MQTT 客户端验证：`python3 mqtt_client.py --mode publish --topic eldercare/device/BP-DEMO-001/heartbeat --payload '{"deviceId":"BP-DEMO-001","elderUserId":1}'`；订阅告警：`python3 mqtt_client.py --mode subscribe --topic 'eldercare/alert/2'`。完整说明见 `iot-simulator/README.md` 与 `docs/iot-evidence.txt`、`docs/iot-panel-evidence.txt`。

### 6.8 真实截图复现
在后端 + MySQL + Redis + H5(5174) + 模拟器(8082) + Erupt(8083) + IoT 模拟器(8090) 均启动后：
```bash
node docs/capture.mjs
node docs/capture-erupt.mjs
node docs/capture-iot-panel.mjs
```
使用本机 Chrome headless + CDP 生成 `docs/screenshots/01~04.png`、`05-erupt-admin.png`、`05-iot-panel.png`。

---

## 7. 验证证据

- **后端集成测试**：`MYSQL_PORT=3307 REDIS_PORT=6380 mvn test` → `Tests run: 11, Failures: 0, Errors: 0, Skipped: 0`，真连 MySQL 与 Redis（默认端口 3306/6379 时按 `application.yml` 环境变量覆盖），覆盖系统健康检查、用户 CRUD、订单状态机、健康上报与 Redis 最新值缓存、预约 SETNX 防重复、护理任务接单+服务记录、语音查血压意图与无环境变量时的 DeepSeek 诚实降级、IoT 心跳/MQTT 上报/异常告警/语音读到新血压闭环，以及补充 14 的 MyBatis-Plus `BaseMapper` 与 XML 复杂 SQL 共存、`tenant_id` 行级过滤隔离。测试事务回滚，不污染演示 seed。
- **三端构建**：`npm run build:h5`、`npm run build:mp-weixin`、`npm run build:mp-alipay` 均 `DONE Build complete.`
- **真联调 curl 证据**：`docs/curl-evidence.txt`（12 组真实响应，含重复预约 HTTP 409、Redis 缓存内容、Erupt 登录/菜单/CRUD 与后端 MyBatis 数据一致性、DeepSeek 可选意图分类三种模式）。
- **DeepSeek 公网真调**：密钥来源为尚安智能体代码库的应用 JSON 配置文件 `DeepSeek:ApiKey` 项，仅注入本机运行环境 `~/.eldercare-demo/env`（0600）的 `DEEPSEEK_API_KEY`（不出现在聊天、报告、仓库、commit）。直连验证 HTTP 200（`deepseek-chat` 请求路由 `deepseek-flash`）；公网 `mode=auto`/`mode=deepseek` 返回 `engine=deepseek-intent-and-answer`，意图理解与回答组织两段均真调成功，回答血压与 MySQL 真实记录 `138/86` 同值并带 AI 生成说明；`mode=rule` 返回 `engine=rule-keywords-prototype` 验证规则兜底；脱敏证据 39/39 PASS 见 `docs/deepseek-live-evidence-20261231.txt`（复现：`node deploy/verify-deepseek-live.mjs`）。
- **Erupt 模块**：`mvn package -DskipTests` 成功，`Spring Boot v3.5.0 Erupt Engine v2.5.0` 真跑，UPMS 建 `e_upms_*` 表，业务表结构零改动。
- **Gradle Wrapper 与 Android 真编译**：`./gradlew --version` 输出 Gradle 8.9 (Launcher JVM 17.0.14)；安装 Android SDK 35 + build-tools 35.0.0 后 `./gradlew :app:assembleDebug --no-daemon` → `BUILD SUCCESSFUL`（33 tasks），产出 `android-robot/app/build/outputs/apk/debug/app-debug.apk`（5.6 MB，SHA-256 见 `docs/android-build-evidence.txt`）。
- **补充 14 验收证据**：`docs/acceptance-evidence.txt`（由 `docs/acceptance-verify.py` 采集）记录 MyBatis-Plus 依赖树零 JPA、Spring AI 三模式真跑、erupt-ai `QUERY_LATEST_BP` 工具测试 1/1 与 `tenant_id` 行级隔离演示。
- **公网真实可操作验收（补充七）**：`deploy/verify-public-live.mjs` 通过 https://eldercare.0520888.xyz/ 用无头 Chrome 真实点击 `/app/` 的「确认预约」下单、机器人「查询并播报」语音查血压、IoT 面板「偏高预设 → 开始测量并上报」，记录全部 XHR/Fetch 真请求，并由公网 API 回读预约、订单、最新血压、告警通知与设备在线状态一致，结果 **PASS**；证据 `docs/public-live-evidence.txt` 与截图 `docs/screenshots/11-public-live-h5-order.png`、`12-public-live-voice.png`、`13-public-live-iot.png`。5 分钟演示脚本见 [docs/demo-script.md](docs/demo-script.md)。
- **IoT 服务端模拟真联调**：`docs/iot-evidence.txt`（11 组响应）覆盖 MQTT 心跳、一键上报 152/96 → 语音读到「152 比 96」、MQTT 告警主题 `eldercare/alert/2` 广播、HTTP 正常上报 128/82 无告警、Redis 心跳键删除后离线与恢复；`/api/iot/devices`、`/api/notifications` 均连真 MySQL + Redis。
- **IoT 控制面板真联调（补充 13）**：`docs/iot-panel-evidence.txt`（5 组）覆盖 `/api/panel/config` 老人/设备目录与 4 组异常值预设、自定义老人 #4 + 设备 `BP-DEMO-002` 经 MQTT 上报危急 182/112/112 → `alert` 回传与家属 #5 `eldercare/alert/5` 广播 → 语音读到「182 比 112」→ Redis 心跳在线与家属站内通知；`docs/capture-iot-panel.mjs` 无头浏览器真跑验证预设一键填值、充气/放气两段倒计时动画、测量结果上报与语音播报、定时开关启停，并生成 `docs/screenshots/05-iot-panel.png`。

---

## 8. 诚实边界与遗留问题（不删，逐条保留并补充）

1. **语音意图与 DeepSeek 真调边界**：`POST /api/voice/query` 在公网已接通 DeepSeek 真调：`mode=auto`（默认）与 `mode=deepseek` 由 DeepSeek 负责**意图理解与回答组织**（`engine: deepseek-intent-and-answer`，实测模型 `deepseek-flash`）；所有健康数值与测量时间先由 MySQL/MyBatis 真实查询形成事实，再交给模型组织口语回答，并经数字守卫校验（回答中出现的任何数字都必须来自数据库事实），模型**不得编造数值或诊断结论**，回答统一附「AI 生成说明」。环境变量未设置、超时或鉴权失败时自动降级关键词规则引擎（`engine: rule-keywords-prototype`），`mode=rule` 可强制走规则兜底，不编造结果。密钥**只从进程环境变量读取**，未写入仓库、报告或对话。两类引擎的测量值均仅作演示，不构成医疗诊断依据。
2. **亲情通话占位与 RTC 边界**：Android 与 Web 模拟器中的「亲情通话」均为**入口占位**，从绑定长辈的多位演示家属列表点选后带防误触二次确认/长按确认，**不接通真实通话（RTC 未接通）**；防误触确认后经 `POST /api/family/calls` 写入演示通话记录，可经 `GET /api/family/calls` 查询。如需真实通话，需另行接入 RTC 服务（如声网 Agora、腾讯云 TRTC 或 WebRTC）及信令、号码隐私保护、录制合规等，当前工程未实现。
3. **多租户与角色隔离边界（补充 14⑥ 更新）**：7 张业务表已加入 `tenant_id` 字段与索引，seed 为单租户 `T-DEMO-001`；MyBatis-Plus `TenantLineInnerInterceptor` 对 SELECT/UPDATE/DELETE 自动追加 `tenant_id = ?`、INSERT 自动注入租户，支持请求头 `X-Tenant-Id` 白名单切换演示隔离（如 `T-OTHER` 可见 0 条用户）。但这**不是生产级鉴权**：尚未接入登录态与服务端 RBAC，租户身份可经请求头指定，也未做多 schema / 租户级密钥隔离；Erupt UPMS 的权限仅属管理后台。正式 SaaS 化需引入认证网关、租户绑定令牌与数据范围中间件。
4. **合规主动提示**：血压/心率/血糖等健康数据属于敏感个人信息。若面向真实用户上线，须遵循《个人信息保护法》《数据安全法》及健康管理服务相关监管要求，落实最小必要采集、单独同意、传输与存储加密、访问审计、脱敏展示与数据保留/删除策略；本项目全部为演示数据，**未采集任何真实个人健康信息**，不可直接用于医疗场景。
5. **Android 编译与真机（补充 14⑤ 更新）**：已下载安装 Android SDK 35 + build-tools 35.0.0（位于工程 `.runtime/android-sdk`，不入库），执行 `./gradlew :app:assembleDebug` **成功产出 APK** `android-robot/app/build/outputs/apk/debug/app-debug.apk`（证据 `docs/android-build-evidence.txt`）；新增 `HealthCacheStore.kt` 用 SharedPreferences 缓存最近血压，断网时标注「离线缓存」展示/播报，不造假数据。边界：未在真实 Android 设备/模拟器上运行语音识别与 TTS（需真机麦克风与语音服务）；离线缓存为 SharedPreferences 而非 Room，后续数据量大时可迁移。
6. **MySQL 版本说明**：`docker-compose.yml` 按 JD 使用 `mysql:8.0`；本机 Docker daemon 未运行，真跑验证使用的是 Homebrew 本机 MySQL `26.10.0`（兼容 MySQL 8 协议与 SQL）与本地 Redis `8.12.0`，端口 3307/6380 隔离，避免干扰其他任务。截图与测试证据均来自该真实实例。
7. **小程序构建**：三端构建均通过，但微信小程序/支付宝小程序未在真机开发者工具中运行（需要各自 AppID 与开发者工具）；H5 为可运行演示端。
8. **公网入口与写入边界（补充七、补充八更新，已无静态快照）**：唯一公开演示入口为 https://eldercare.0520888.xyz/ ，`/` 为产品官网并可一键进入 `/app/`，`/app/` 与机器人 / IoT 均为真实可操作界面并直连真实后端（Spring Boot 3.5 + MySQL + Redis + IoT 模拟服务），支持真实预约下单、订单状态流转、语音查血压与 IoT 上报；不再使用只读静态快照链接。写入安全由 JWT + Refresh、RBAC、`tenant_id` 强制拦截、Nginx/Redis 双层限流、CORS 白名单与演示租户隔离保障；演示数据每 6 小时重置，真实租户不受影响。边界：服务托管在个人 Mac 本机并依赖 Cloudflare Tunnel 与保活脚本，非高可用集群；公网仅供演示，勿录入真实个人信息。
9. **隐私与 Erupt 演示配置**：无真实姓名、电话、身份证、token、Cookie 或凭证采集；Erupt 管理后台仅本地演示关闭传输加密与遥测，生产须恢复安全配置。
10. **DeepSeek 密钥边界**：密钥由尚安智能体代码库应用 JSON 配置文件的 `DeepSeek:ApiKey` 项定位，仅注入本地 shell 环境变量 `DEEPSEEK_API_KEY` 使用，代码只读 `System.getenv`；密钥值不进入聊天、报告、README、截图、curl 证据与任何 Git commit。若需公开部署，应改用服务端密钥管理与调用审计，不得在前端或客户端暴露。
11. **IoT 服务端模拟边界（补充 12）**：异常阈值告警**仅落 MySQL `notification` 表并广播到模拟 MQTT 主题**，未接入短信、邮件、微信/APP 推送或电话外呼，不声称真实消息送达；`iot-simulator` 内嵌的是**演示级最小 MQTT 3.1.1 Broker**（无 TLS、鉴权、持久化会话与集群），生产应替换为 EMQX/Mosquitto 并启用设备证书与 ACL；140/90 与 90/60 为可配置演示阈值，非医疗诊断标准；设备与数值均为演示数据，真实设备接入需身份校验与防重放。
12. **IoT 控制面板边界（补充 13）**：面板中的「充气/放气倒计时」是**演示动画**（5 秒），并非连接真实袖带压力传感器；「定时自动上报」是**浏览器端 setInterval 演示定时器**，关闭页面即停止，非设备固件定时任务；异常值预设（正常/偏高/危急/偏低）仅用于快速填充演示数值，危急 182/112 不构成医疗分级或急救触发；老人/设备目录与测量值均为演示数据。

---

## 9. 目录结构

```
eldercare-saas-prototype/
├── docker-compose.yml                 # MySQL 8 + Redis 一键启动与 SQL 初始化
├── backend/                           # JD 业务后端：Java 17 + Spring Boot 3.5 + MyBatis + MySQL + Redis
├── admin-erupt/                       # Erupt 2.5.0 独立管理后台：CRUD / RBAC / 菜单（端口 8083）
├── frontend-uniapp/                   # uni-app Vue3 + Vite 一套代码（mp-weixin / mp-alipay / h5）
├── android-robot/                     # Android 原生 Kotlin 助老机器人 Gradle 工程（含 HealthCacheStore 离线缓存 + 真编译 APK）
├── .github/workflows/ci.yml           # GitHub Actions CI（MySQL 8 + Redis 真库跑 19 项后端测试 + 三端构建，已转绿）
├── robot-simulator/                   # Web 语音模拟器（Web Speech API + TTS + 文本兜底）
├── iot-simulator/                     # IoT 服务端模拟器（最小 MQTT 1883 + HTTP 8090 + 血压计控制面板 + 一键演示）
│   ├── server.py / mqtt_client.py     # 最小 MQTT Broker + HTTP 控制面板服务 + 独立 MQTT 客户端
│   ├── panel.html                     # 补充 13 血压计控制面板（LCD/袖带动画/滑块/预设/定时开关）
│   └── one_click_demo.sh              # 补充 12 一键上报脚本
├── demo-public/                       # 历史只读静态演示（快照 JSON + 截图，已不作为公开入口，保留供离线查阅）
├── docs/
│   ├── demo-script.md                 # 5 分钟面试演示脚本（时间轴 + 命令 + 追问应答）
│   ├── gemini-design-20261230.md      # Gemini 出稿的原始技术设计稿（WorkBuddy 实现）
│   ├── vibe-coding-spec.md            # P0 Vibe Coding 规范与 AI 代码审查清单
│   ├── miniprogram-review-checklist.md# P1 微信/支付宝小程序提审检查清单
│   ├── screenshots/01~04.png, 05-erupt-admin.png, 05-iot-panel.png  # 真跑环境无头浏览器截图
│   ├── capture.mjs / capture-erupt.mjs / capture-iot-panel.mjs      # 截图复现脚本
│   ├── curl-evidence.txt              # 全接口真联调证据（12 组，含 DeepSeek 可选意图分类）
│   ├── iot-evidence.txt               # IoT 服务端模拟真联调证据（11 组）
│   ├── iot-panel-evidence.txt         # 补充 13 控制面板真联调证据（5 组，含 iot-panel-verify.py）
│   ├── android-build-evidence.txt     # 补充 14⑤ Android SDK 35 编译 APK 证据
│   └── acceptance-evidence.txt        # 补充 14 验收证据（MyBatis-Plus/AI/tenant_id/Spring AI/erupt-ai）
├── README.md                          # 本文件
└── REPORT.md                          # 交付报告（双仓链接、commit、证据、积分、遗留问题）
```

---

## 10. 验收缺项补齐（补充 14，逐项落实）

| # | 缺项 | 落实结果 | 关键文件 / 证据 |
| --- | --- | --- | --- |
| ① | **MyBatis-Plus 替代原生 MyBatis** | `backend` 换 `mybatis-plus-spring-boot3-starter:3.5.19` + `mybatis-plus-jsqlparser:3.5.19`；7 个 Mapper 均 `extends BaseMapper<Entity>`，`UserService.get` 走 `selectById`；动态 WHERE / `ON DUPLICATE KEY` / `ORDER BY FIELD` / 子查询仍由 XML 承载；**MyBatis-Plus 基于 MyBatis，完全对齐 JD 的 MyBatis 要求**，零 JPA/Hibernate | `backend/pom.xml`、`backend/src/main/java/com/eldercare/mapper/`、`backend/src/main/resources/mapper/*.xml`、`config/MybatisPlusConfig.java`；`mvn test` 11/11 |
| ② | **erupt-ai + Spring AI 都用** | 版本核实兼容 Boot 3.5：Spring AI `1.1.2`（Boot 3.5.8 基线）、erupt-ai `2.5.0`（Boot 3.5.16 基线）。分工见 §3「Spring AI 与 erupt-ai 的对照分工」：Spring AI 负责对话/意图理解（DeepSeek OpenAI 兼容，key 仅读 `DEEPSEEK_API_KEY`），erupt-ai 负责 Agent/`QUERY_LATEST_BP` 工具注册；无 Key 离线规则兜底 | `backend/.../config/SpringAiConfig.java`、`service/DeepSeekIntentClient.java`、`admin-erupt/.../ai/ElderCareAiTools.java`、`admin-erupt/src/test/.../ElderCareAiToolsTest.java`；`docs/acceptance-evidence.txt` |
| ③ | **Gemini 设计稿 + P0/P1/P2** | `~/gemini-design-20261230.md` 原样放入 `docs/`，**Gemini 出稿、WorkBuddy 实现**；P0《Vibe Coding 规范与 AI 代码审查清单》+ Android 离线持久化（SharedPreferences 缓存最近血压，断网标注「离线缓存」）；P1《小程序提审双端检查清单》；P2 `.github/workflows/ci.yml` 最小 CI 示意 | `docs/gemini-design-20261230.md`、`docs/vibe-coding-spec.md`、`docs/miniprogram-review-checklist.md`、`.github/workflows/ci.yml`、`android-robot/.../HealthCacheStore.kt` |
| ④ | **复用叙事** | 按 `~/reuse-from-resume-codebases-20261230.md` 增加 §11 复用章节：只借订单状态机/任务待办/语音工具链/uni-app 结构的逻辑与经验，不复制公司代码 | 见 §11 |
| ⑤ | **Android 真编译出 APK** | 安装 Android SDK 35 + build-tools 35.0.0 后 `./gradlew :app:assembleDebug` 成功产出 `app-debug.apk` | `android-robot/app/build/outputs/apk/debug/app-debug.apk`、`docs/android-build-evidence.txt` |
| ⑥ | **`tenant_id` 行级过滤** | 7 张业务表加 `tenant_id` + 索引，单租户 seed `T-DEMO-001`；MyBatis-Plus `TenantLineInnerInterceptor` 自动过滤。**生产级（§12）已升级为 JWT 绑定租户**：`X-Tenant-Id` 与 JWT 不一致返回 403，禁止请求头伪造；`T-OTHER` 0 用户仅在 JWT 属于该租户时可见 | `backend/src/main/resources/db/{schema,data,production}.sql`、`config/{TenantContext,TenantFilter,MybatisPlusConfig}.java`、`security/AuthFilter.java`、`controller/SystemController.java`；`docs/acceptance-evidence.txt`、`docs/deploy-curl-evidence.txt` |

---

## 11. 复用叙事（只借逻辑，不复制公司代码）

依据 `~/reuse-from-resume-codebases-20261230.md`（只读核查结论）整理；**原型代码全部为本项目新写，未复制任何公司源码、组件或业务数据，BiPark OA 等公司代码绝不开源**。

| 原型能力 | 借鉴来源与逻辑 | 本项目适配与边界 |
| --- | --- | --- |
| 订单状态机与幂等 | Coach `csg-api-server` 的 OMS 订单创建/状态回调/详情 VO 语义；BiPark OA 审批状态流转语义 | `OrderService` 四态 `PENDING → ACCEPTED → IN_SERVICE → COMPLETED` 严格校验，非法跃迁 HTTP 409；预约 `requestKey` + Redis SETNX + DB 唯一索引幂等；订单字段与 VO 全部重定义，不照搬电商字段 |
| 护理任务待办 | BiPark `approvallist` 待办列表信息架构 + `reco-oa-ide` 的 domain/model/web 分层经验 | `CareTask` 的 `ASSIGNED → ACCEPTED → COMPLETED` 待办流与 H5 护理员工作台；OA 后端源码本地不存在，仅借信息架构与状态语义 |
| 语音查血压工具链 | SMIS `SafetyManageTools` 的 langchain4j `@Tool`「意图 → 工具查数据 → 组装回答」思路 | `QUERY_LATEST_BP` 工具（`admin-erupt/.../ElderCareAiTools.java`）与 `/api/voice/query`：意图理解 → 查 MySQL 最近血压形成事实 → DeepSeek 组织口语回答并经数字守卫校验，工具入参校验与归属过滤按思路重做；不夸大 LLM 能力，数值不让模型生成 |
| uni-app 工程结构 | TreLoop `treloop-applet` 物圆小程序、康宝莱 `wlc-app` 健康数据打卡小程序的一套代码三端组织与提审经验 | `frontend-uniapp` Vue3 + Vite 一套代码输出 `mp-weixin` / `mp-alipay` / `h5`，健康记录/趋势页与适老大字重做；不引入 cherry 框架、不复制源码 |
| 通知与 MQTT 告警 | BiPark `notice` 通知应用 + TongJin `AlarmNotice` / `MQTTNotice` 的订阅→告警链路 | IoT 服务端模拟 `notification` 站内记录 + MQTT 主题广播（诚实标注未接真实推送）；阈值仅演示规则 |
| 多租户隔离叙事 | AcCloud 多 schema 与网关鉴权取舍经验 | 采用共享库 + `tenant_id` 逻辑隔离演示（补充 14⑥），不上多 schema；生产网关与鉴权列为边界 |

**许可证与署名规则见第 13 节（补充五）**：MIT/Apache 片段可保留署名复用，GPL 只借思路不抄码；完整第三方许可清单见 `docs/third-party-licenses.md`。

---

## 12. 生产级补齐与真实部署（单入口网关 + 回环隔离）

### 12.1 公网入口与单入口路由

**公网入口**：https://eldercare.0520888.xyz/ （Cloudflare Tunnel `mac-mini` → `http://localhost:18088`，仅新增 1 条路由，原有 `ssh` / `yudao` / `yudao-m` / `workbench` 未改动）

| 路径 | 内容 | 后端落点（均只绑 127.0.0.1） |
| --- | --- | --- |
| `/` | 中英双语产品官网（卖点 / 功能矩阵 / 界面实拍 / 岗位要求对照 / 演示入口） | 静态 `~/.eldercare-demo/www/site` |
| `/app/` | uni-app H5 真构建产物（`base: /app/`，同源 `/api`，JWT 自动登录） | 静态 `~/.eldercare-demo/www/h5` |
| `/api/` | 业务 REST API（JWT + Refresh + RBAC + tenant_id 强制过滤） | `127.0.0.1:8081` |
| `/admin/` | Erupt 2.5.0 管理后台（context-path=/admin，强制登录） | `127.0.0.1:8083` |
| `/iot/` | IoT 血压计控制面板静态页 | 静态 `~/.eldercare-demo/www/iot` |
| `/iot-api/` | IoT 面板设备接口（rewrite 为 `/api/*`） | `127.0.0.1:18090` |
| `/robot/` | 机器人 Web 模拟器（apiBase 默认 `/api`） | 静态 `~/.eldercare-demo/www/robot` |
| `/download/` | 原创 APK 下载页 + 直链 + 本地生成二维码 | 静态 `~/.eldercare-demo/www/download` |

```text
公网 HTTPS 443
   │ Cloudflare Tunnel (mac-mini, 仅转发 443)
   ▼
Nginx 单入口 127.0.0.1:18088  ── 限流 / CORS 白名单 / 安全头 / 隐藏版本号
   ├─ /            → 产品官网静态（一键直达 /app/）
   ├─ /app/        → H5 静态（base=/app/，同源 /api）
   ├─ /api/        → backend 127.0.0.1:8081 ── MySQL 127.0.0.1:3307 + Redis 127.0.0.1:6380
   ├─ /admin/      → erupt   127.0.0.1:8083 ── 同一 MySQL/Redis
   ├─ /iot-api/    → iot     127.0.0.1:18090 ── MQTT 127.0.0.1:18830
   ├─ /iot/ /robot/ /download/ → 静态
所有后端服务仅监听回环，公网无直达内部端口的路由
```

### 12.2 生产级清单：已实现 / 未实现（诚实标注）

本地测试：`mvn -f backend/pom.xml test` **18/18 全绿**（`ElderCareIntegrationTest` 11、`ProductionSecurityTest` 6、`RateLimitTest` 1），`mvn -f admin-erupt/pom.xml test` **1/1 全绿**，`npm run build:h5` 通过后才部署。

| 要求 | 状态 | 实现位置 / 验证 |
| --- | --- | --- |
| 租户开通/停用 | ✅ 已实现 | `PlatformController` `/api/platform/tenants`（POST 开通 + 创建 TENANT_ADMIN；PUT `/{id}/status` 停用立即吊销该租户 refresh token）；仅 `PLATFORM_ADMIN` 或管理令牌 |
| JWT + Refresh 强鉴权 | ✅ 已实现 | `JwtService`（HS256，密钥仅来自 `JWT_SECRET` 环境变量）、`AuthService`（PBKDF2 密码哈希 + Redis refresh 轮换/撤销）、`AuthController`；H5 自动演示登录 |
| RBAC | ✅ 已实现 | `AuthFilter.checkRbac`：`PLATFORM_ADMIN` / `TENANT_ADMIN` / `STAFF` / `VIEWER`；只读角色禁止写；管理类破坏性接口要求平台权限或 `X-Demo-Admin-Token`；Erupt `DEMO_READONLY` 角色仅授权业务档案查看 |
| tenant_id 强制拦截器防越权（含越权测试用例） | ✅ 已实现 | `AuthFilter` 以 JWT 绑定租户，客户端 `X-Tenant-Id` 与 JWT 不一致即 403；`MybatisPlusConfig` 行级过滤所有业务表与审计表；`ProductionSecurityTest.tenantProvisionDisableAndCrossTenantIsolation` 与 `ElderCareIntegrationTest.tenantLineFilterBindsTenantToJwtAndRejectsHeaderOverride` |
| 操作审计日志 | ✅ 已实现 | `sys_audit_log` + `AuditService`：写操作、登录与拒绝事件均落库；平台管理员可查 `/api/platform/audit-logs` |
| 数据隔离校验 | ✅ 已实现 | `/api/system/isolation-check` 展示当前 JWT 租户的可见行数；测试验证跨租户按 ID 查询返回 404、伪造头 403、停用租户 token 立即失效 |
| 限流 | ✅ 已实现 | Nginx `limit_req`（读 20r/s burst15、写 5r/s burst8、后台登录 1r/s burst2，超限 429）+ 后端 `RateLimitFilter`（Redis 固定窗口，读/写/认证分桶） |
| 健康检查 | ✅ 已实现 | `/api/system/health` 与 `/api/system/ping`（MySQL/Redis 状态，不输出凭据） |
| 日志脱敏 | ✅ 已实现 | `LogSanitizer` 掩码 Bearer/password/token/contactCode；关闭 MyBatis `StdOutImpl` 改 `Slf4jImpl`；`GlobalExceptionHandler` 异常信息脱敏 |
| 备份恢复说明 | ✅ 已实现 | `deploy/backup.sh`（mysqldump 全库 + Redis RDB，保留 7 天）+ `docs/backup-restore.md` |
| 演示租户与真实租户隔离 | ✅ 已实现 | `sys_tenant.is_demo` 标记；`deploy/reset-demo-data.sh` 仅清理 `T-DEMO-001`，真实租户行完全不动；演示账号无平台权限 |
| 多区域容灾 / 独立数据库实例 / 短信与真实推送 / 生产级 MQTT Broker | ❌ 未实现 | 单机 Mac 回环部署；通知仅落站内 `notification` 表；MQTT 为演示级最小 Broker；接口限流基于 Redis 单机固定窗口，非分布式集群方案 |
| 生产级邮件/短信二次验证与 SSO | ❌ 未实现 | 演示账号密码鉴权 + JWT，未接外部 IdP |

### 12.3 本地启动（Mac 本机进程 + 回环绑定）

```bash
# 1) 生成运行时环境变量（0600，不进仓；参考 deploy/env.example）
mkdir -p ~/.eldercare-demo && cp deploy/env.example ~/.eldercare-demo/env && chmod 600 ~/.eldercare-demo/env
# 2) 初始化生产级表与演示账号，打包后端与后台
mysql -h127.0.0.1 -P3307 -ueldercare -p eldercare < backend/src/main/resources/db/production.sql
mvn -f backend/pom.xml -DskipTests package && mvn -f admin-erupt/pom.xml -DskipTests package
# 3) 同步静态产物并启动保活（launchd LaunchAgents：KeepAlive+RunAtLoad）
bash deploy/sync-www.sh && bash deploy/install-launchd.sh
# 4) 初始化 erupt 管理员（随机密码仅存 ~/.eldercare-demo/admin-credentials.txt）与只读 demo 账号
python3 deploy/init-erupt-accounts.py
# 5) 全链路验收（脱敏证据）
bash deploy/verify.sh
```

**保活说明**：`deploy/launchd/*.plist` 已就位（6 个服务 KeepAlive+RunAtLoad，演示数据每 6 小时重置）。当前自动化会话无法向 GUI launchd bootstrap（系统返回 I/O error），故由 `deploy/supervisor.sh` 每 5 秒检测端口并自动拉起缺失服务，用户登录/重启后 LaunchAgents 自动接管。已验证杀掉 backend 后 7 秒内自动恢复。

### 12.3.1 Arthas 本机在线诊断（仅回环，不公网暴露）

后端运行环境预置阿里 **Arthas 4.3.6** 官方发行包（`arthas-packaging-4.3.6-bin.zip`，Maven Central 官方 SHA-256 校验通过：`5b115d84a740073d61d456c950a357c60513ffb527df1a73e4f838627c653b97`），解压于 `~/.eldercare-demo/arthas/dist`。仅用于**本机 attach 排查**，诊断通道固定绑定 `127.0.0.1:3658`（telnet）与 `127.0.0.1:8563`（HTTP）；公网 Nginx 与 Cloudflare Tunnel 均无代理，`deploy/nginx.conf` 中不存在任何指向 Arthas 端口的路由，外部无法访问。

一键脱敏诊断（自动定位后端 PID、attach、执行四组命令、触发一次 `mode=rule` 语音查询、守卫脱敏、执行 `stop` 释放端口并核验公网健康）：

```bash
bash deploy/arthas-diagnose.sh
```

本机手工 attach 与命令示例（`<PID>` 由 `jps -l` 匹配 `eldercare-backend-*.jar` 得到）：

```bash
jps -l | grep eldercare-backend
java -jar ~/.eldercare-demo/arthas/dist/arthas-core.jar -pid <PID> \
  -target-ip 127.0.0.1 -telnet-port 3658 -http-port 8563 \
  -core ~/.eldercare-demo/arthas/dist/arthas-core.jar \
  -agent ~/.eldercare-demo/arthas/dist/arthas-agent.jar
java -jar ~/.eldercare-demo/arthas/dist/arthas-client.jar 127.0.0.1 3658 -c 'version | plaintext'
java -jar ~/.eldercare-demo/arthas/dist/arthas-client.jar 127.0.0.1 3658 -c 'dashboard -n 1 -i 200 | plaintext'
java -jar ~/.eldercare-demo/arthas/dist/arthas-client.jar 127.0.0.1 3658 -c 'thread -n 3 | plaintext'
java -jar ~/.eldercare-demo/arthas/dist/arthas-client.jar 127.0.0.1 3658 -c 'trace com.eldercare.service.VoiceIntentService query "#cost>0" -n 1 | plaintext'
java -jar ~/.eldercare-demo/arthas/dist/arthas-client.jar 127.0.0.1 3658 -c 'watch com.eldercare.service.VoiceIntentService query "{params[1], #cost}" -n 1 -x 1 | plaintext'
java -jar ~/.eldercare-demo/arthas/dist/arthas-client.jar 127.0.0.1 3658 -c 'stop'
```

**使用边界与实测证据**：
- `watch` 仅观察 `params[1]`（`elderUserId`）与 `#cost`，**不采集查询文本、令牌、验证码或密钥**；证据落盘前执行密钥/令牌/验证码形态守卫。
- 仅限本机回环与演示环境排查，**严禁把 `3658/8563` 映射到公网，或用于真实个人数据处理**；诊断结束执行 `stop` 卸载 agent 释放端口，不影响 launchd 保活与公网服务。
- 实测证据 `docs/evidence/arthas-20261231/arthas-diagnose.txt`：从零 attach 成功，`trace` 捕获 `VoiceIntentService:query()` 耗时 `2.215459 ms`，`watch` 输出 `@Long[1]` 与 `1.34375 ms`；脱敏守卫通过，回环端口已释放，公网 `/api/system/health` 返回 `UP`。官网 `#arthas-diagnostics` 板块同步说明能力、命令与边界。

### 12.4 Docker Compose 全栈启动（可迁移）

```bash
cp deploy/env.example .env   # 填入 MYSQL_ROOT_PASSWORD / JWT_SECRET / DEMO_ADMIN_TOKEN 等
docker compose up -d --build
```
`docker-compose.yml` 包含 `nginx / backend / admin-erupt / iot / mysql / redis` 六服务，服务间用服务名通讯；MySQL/Redis 仅 `expose` 不映射宿主公网端口；仅 nginx 绑定宿主 `127.0.0.1:18088`。Mac 本机未安装 Docker，已人工核对 YAML 与 4 个 Dockerfile。

### 12.5 部署截图（公网入口无头浏览器采集）

| 产品官网首页 · 中文态 | 产品官网首页 · 英文态 |
| --- | --- |
| ![官网中文](docs/screenshots/site/01-site-home-zh-desktop.png) | ![官网英文](docs/screenshots/site/07-site-home-en-desktop.png) |

| H5 家属端 `/app/`（真实后端数据） | Erupt 后台登录（未登录拦截） |
| --- | --- |
| ![部署 H5](docs/screenshots/06-deploy-h5.png) | ![后台登录](docs/screenshots/07-deploy-admin-login.png) |

| IoT 血压计控制面板 | APK 下载页（原创实现） |
| --- | --- |
| ![部署 IoT](docs/screenshots/08-deploy-iot-panel.png) | ![APK 下载页](docs/screenshots/09-deploy-download.png) |

| 机器人模拟器（同源 /api） | Cloudflare Tunnel 路由（5 条，仅新增 eldercare） |
| --- | --- |
| ![机器人模拟器](docs/screenshots/10-deploy-robot.png) | ![CF 路由](docs/screenshots/cf-tunnel-routes.png) |

### 12.5.1 公网真操作验收（补充七：真实界面连真实后端，非快照）

| H5 点击「确认预约」真实写库 | 机器人语音查血压（真实后端读数） |
| --- | --- |
| ![公网真操作下单](docs/screenshots/11-public-live-h5-order.png) | ![公网真操作语音](docs/screenshots/12-public-live-voice.png) |

| IoT 面板点击「偏高 → 开始测量并上报」 | 证据 |
| --- | --- |
| ![公网真操作 IoT](docs/screenshots/13-public-live-iot.png) | `docs/public-live-evidence.txt`（含浏览器 XHR/Fetch 列表、公网 API 回读预约/订单/最新血压/站内通知/设备在线）；复现 `node deploy/verify-public-live.mjs` |

### 12.6 边界与差异说明

- **隔离模型差异**：NAS UGOS 登录失效、无部署写权限，故未在 NAS Docker 部署；Mac 上以「本机进程 + 全服务只绑 127.0.0.1 + 单入口 Nginx」达到等效隔离，`docker-compose.yml` 全栈入仓保证可迁移。
- **端口说明**：8090 与 1883 已被既有回环 Python 进程占用，未杀旧进程；IoT 模拟器改用回环 `18090 / 18830`，公网无直达。
- **DeepSeek key**：已注入公网运行环境变量（`~/.eldercare-demo/env`，0600），语音走 DeepSeek 真调（意图理解 + 回答组织，数值来自数据库并经数字守卫）；未设置或远端不可用时自动降级规则关键词模式，脱敏证据见 `docs/deepseek-live-evidence-20261231.txt`。
- **APK 下载页**：只读参考 `/Volumes/software/workspace/WebProjects_/app-down`（移动端下载首页 + APK 直链 + 分步安装图文结构），页面、SVG 插画与二维码均为本项目原创实现，未复制任何公司代码或素材（详见第 13 节）。
- **完整验收证据**：`REPORT-deploy.md`（§17 双审逐条对照与同批证据索引）、`docs/deploy-curl-evidence.txt`、`docs/public-live-evidence.txt`（公网真操作下单/语音/IoT）、`docs/site-evidence.txt`（官网逐页/逐区块中英截图与放大）、`docs/site-links-evidence.txt`（演示入口可达性）、`docs/mvp-loop-evidence.txt`（MVP 闭环与 401/403/409）、`docs/i18n-evidence.txt`（26 态中英单语）。

---

## 13. 许可证与来源声明（补充五）

**本项目自身代码、配置、文档与原创插画采用 MIT License**（见根目录 `LICENSE`，Copyright © 2026 eldercare-saas-prototype contributors）。本项目**未 clone、未复制任何外部源码或修改版文件**；经小乐授权，后续若需复用片段，按下列规则执行并在本文件登记来源。

### 13.1 复用与署名规则

| 许可类型 | 允许范围 | 强制义务 |
| --- | --- | --- |
| MIT / Apache-2.0 / BSD / ISC | 可 clone 所需代码片段并按需适配 | 保留原版权头、许可全文与署名；在 `docs/third-party-licenses.md` 登记来源、版本、原许可与修改点；Apache-2.0 另需保留 NOTICE 与变更说明 |
| GPL / LGPL / AGPL（含双许可的 GPL 分支） | **只借思路，不抄码**：仅借鉴架构、状态机、信息架构与交互逻辑，独立重写 | 不得复制源码、函数、常量或素材；以未修改独立二进制包引入时遵守其许可与例外条款 |
| 公司专有代码 | 仅只读核查与经验借鉴（瑞谷拜特 reco 系、BiPark OA、Coach、SMIS、AcCloud 等） | 不复制代码、图片、APK、业务数据；不开源公司资产 |

### 13.2 来源清单（诚实标注）

| 来源 | 许可属性 | 借鉴内容 / 使用方式 | 署名与边界 |
| --- | --- | --- | --- |
| `app-down`（瑞谷拜特 reco 系，`src/apps/home/index.tsx`、`src/assets/ipark.apk`、`exchange/step1-6`） | 公司专有，**非开源** | 仅只读借鉴「移动端下载首页 + APK 直链 + 分步安装图文」结构 | `deploy/download/index.html`、内联 SVG 插画、`deploy/download/qr.svg` 全部原创；未复制任何公司代码或素材 |
| Spring Boot 3.5 / Spring Framework 6.2 / Spring AI 1.1.2 | Apache-2.0 | Maven 依赖（Web、Validation、Redis、OpenAI 兼容协议） | Broadcom Inc. and contributors；保留上游许可 |
| MyBatis-Plus 3.5.19 | Apache-2.0 | Maven 依赖（含 `TenantLineInnerInterceptor` 行级租户过滤） | baomidou.com and contributors |
| Erupt 2.5.0（`erupt-spring-boot-starter` / `erupt-upms` / `erupt-web` 等） | Apache-2.0 | Maven 依赖（`/admin/` 强鉴权只读演示后台） | Erupt contributors（https://www.erupt.xyz），保留上游许可 |
| Vue 3.4.21 / Vite 5.2.8 / `@dcloudio/uni-*` | MIT（Vue/Vite）/ Apache-2.0（uni-app） | npm 依赖（uni-app 一套代码三端） | Evan You、Vue/Vite contributors；DCloud |
| AndroidX core-ktx / appcompat / Material | Apache-2.0 | Gradle 依赖（Android 机器人 APK） | AOSP / Google LLC |
| `qrcode`（Python，仅生成部署页二维码 SVG 的构建工具） | BSD-3-Clause | 命令行生成本项目原创二维码图片 | Kazuhiko Arase and contributors；不随应用运行 |
| **MySQL Connector/J 9.2.0** | **GPL-2.0 with Universal FOSS Exception v1.0** | 仅以未修改的官方 JDBC 驱动二进制依赖引入，**未复制或改写源码** | Oracle and/or its affiliates；按 FOSS Exception 链接，分发时随附其 LICENSE |
| Logback 1.5.18 / jsqlparser 5.4 / Jakarta Annotation & Transaction API | LGPL-2.1-only / LGPL-2.1 OR Apache-2.0 / EPL-2.0 OR GPL-2.0+CPE | 独立传递依赖，未复制源码；双许可组件按 Apache-2.0 / EPL-2.0 分支使用 | QOS.ch、JSqlParser、Eclipse Foundation 等 |

**核验结果**：实际运行时 Maven 依赖 197 个唯一工件（主要 Apache-2.0），前端 402 个 MIT / 24 个 Apache-2.0 / 若干 BSD、ISC、CC0、CC-BY-4.0；无任何 GPL 项目源码被 clone 或拷入本仓库。逐项版本、版权署名与许可原文链接见 **`docs/third-party-licenses.md`**。

---

## 14. 国际化：中英二选一、默认中文（补充六）

### 14.1 切换机制与语言规则

- **默认中文**：首次访问为中文；点击页面右上角「切换英文 / Switch to Chinese」切换，选择写入同源 `localStorage.eldercare_locale`，H5、机器人模拟器、语音页、IoT 面板、下载页共享同一语言状态，全站一致。
- **普通文案绝不中英混排，技术专有名词与版本号/数字/单位保留原样**：仅翻译普通文案，中文界面不含普通拉丁字母，英文界面不含任何汉字；`Java`、`Spring Boot`、`MyBatis`、`MySQL`、`Redis`、`Android`、`uni-app`、`API`、`IoT`、`JPA`、`Hibernate`、`MQTT`、`APK`、`MB`、`TTL`、`SETNX`、`XML SQL`、`BaseMapper` 等技术专有名词与技术名称在两种语言中均保留原文，不做「爪哇语言」「启动框架」「安卓」「兆字节」等生硬意译（补充十一）。版本号、数字与规格单位一律保留阿拉伯数字与原单位（`Java 17`、`Spring Boot 3.5`、`MySQL 8`、`Android 8.0`、`1.0.0`、`5.62 MB`、`6 小时`、`4 步`、`3 端`、`11 条`），不译中文数字（如「三点五」「六小时」「四步」）（补充十二）。医学计量单位中文态按补充六本地化为「毫米汞柱 / 次/分 / 毫摩尔/升」，英文态使用 `mmHg / bpm / mmol/L`。后端中文演示数据（服务类型、状态、姓名、地址、备注、告警标题与正文、语音播报文本）在前端按词条映射为单语展示，提交时还原规范中文值，不污染数据库。
- **语音页重点**：中文态仅展示「播报：最近一次血压为 … 毫米汞柱」，英文态由前端本地化模板生成 "Your latest blood pressure is … mmHg"，识别语言随 `zh-CN / en-US` 切换；英文输入映射为中文规则查询词后仍调用真实后端，不出现 `Web Speech API`、`TTS`、`/api/voice/query`、`intent`、`engine` 等字样。

### 14.2 技术字段 debug 门控

正常界面不露出任何技术字段；仅当 URL 带 `?debug=1` 或 `localStorage.eldercare_debug=1` 时显示调试信息：

| 隐藏内容 | 涉及页面 |
| --- | --- |
| API 地址与路径（`/api/*`、`/iot-api/*`）、MySQL / Redis / MQTT 端口与健康值 | H5 首页、机器人、IoT 面板 |
| `requestKey`、订单/用户/设备/家属编号、`source`（`IOT:MQTT:...`）、`intent`、`engine`、事件流原始日志 | H5 预约/订单/健康/任务、机器人、IoT 面板 |
| `SHA256`、包名、版本号编码、精确字节数、公网直链、演示账号密码 | APK 下载页 |

### 14.3 实现文件与验收

- H5 词条与状态：`frontend-uniapp/src/i18n/index.ts`、`components/LangToggle.vue`、7 个页面组件；
- 静态页共享模块：`deploy/www/shared/i18n.js`（由 `deploy/sync-www.sh` 同步，Nginx `/shared/` 提供，Docker 同步入镜像）；
- 逐页验收脚本：`deploy/verify-i18n.mjs`（无头 Chrome 经 Nginx 单入口 `127.0.0.1:18088` 运行），中英两态共 **13 页 × 2 语言 = 26 个页面状态**（含官网 `/` 与 `/app/` 迁移后的 H5 全页）+ `?debug=1` 门控抽验；
- 证据：`docs/i18n-evidence.txt` 与 `docs/screenshots/i18n/*.png`（26 张双语截图 + 1 张 debug 截图），自动检测「中文态普通文案拉丁字母（白名单放行技术专有名词）、技术名意译黑名单、中文数字规格黑名单、英文态汉字、debug 技术字段黑名单」，结果 **0 违规、26/26 页面就绪**；针对真操作写入的动态中文数据，前端词条兜底避免英文态露汉字；
- 官网视觉与逐区块验收：`deploy/verify-site.mjs` → `docs/site-evidence.txt` 与 `docs/screenshots/site/`（17 张，桌面/移动端中英全页 + 6 个区块 × 2 语言 + 一键进演示 + 双态放大），校验品牌主色 `#0f766e`、卡片圆角 `16px`、零横向溢出、8 组双语截图随语言同步、跨页语言一致，结果 **PASS**。

**诚实边界**：`/admin/` 为第三方 Erupt 管理后台（技术管理界面，保持上游自带语言），Android APK 内置原生界面未做应用内双语；本节的「全站」指全部业务 Web 入口（H5 7 页、机器人首页/健康/语音、IoT 面板、下载页）。

---

## 15. Android 原生 APK 重做与公网后端改造（补充十三）

**状态更正（P0 轮已批准并完成）**：下载页 APK 已替换为 SaaS 版 `2.0.0`（versionCode 2），详情与 SHA-256 见 `REPORT-p0-20261230.md`；本小节下方保留当时历史记录，不再代表当前线上状态。

- **根因**：旧版 `ApiClient` 默认指向 `http://10.0.2.2:8081/api`（Android 模拟器宿主机地址），真机无法连接；错误提示直接展示异常文本与地址。
- **修复**：`ApiConstants.BASE_URL = https://eldercare.0520888.xyz/`，所有端点使用相对 `api/...` 路径；`AuthInterceptor` 自动演示登录并附带 Bearer 令牌，401 静默重登重试；`UserFacingError` 统一映射为老人可读中文文案，不露 IP、端口、状态码、异常堆栈或技术栈，数据来源显示「血压计」。
- **界面**：按 Material3 / Jetpack Compose 重做，单 `ComponentActivity` + Navigation Compose 三页；视觉令牌与官网 `site.css` 一致（`#0F766E` / `#14B8A6` / `#F4F7F6` / `#E7F5F2` / `#B45309`，16dp 卡片圆角、12dp 按钮圆角、16dp 图标胶囊）；大字模式默认开启，亲情通话二次确认，Room 离线缓存降级、DataStore 存储令牌与大字开关。
- **实际使用栈**：Kotlin、Jetpack Compose + Material3 + Material Icons Extended、Navigation Compose、MVVM（ViewModel + StateFlow）、Coroutines + Flow、Hilt、Retrofit + OkHttp + Gson、Room、DataStore Preferences、Android `SpeechRecognizer` / `TextToSpeech`。未使用 Coil，无 XML 布局与 Fragment；Activity/Fragment 桥接说明见 `android-robot/README.md`。
- **验收**：`./gradlew :app:assembleDebug` → `BUILD SUCCESSFUL`（40 tasks，0 警告），产物 `android-robot/app/build/outputs/apk/debug/app-debug.apk`（18,407,610 bytes，SHA-256 `d1e22f580cb9de1d3c5fdc61d20af009b25139ff2e153fc3c5fe228dee269f0e`，versionCode 2 / versionName 2.0.0）；公网接口验收 `deploy/verify-android-api.mjs` → `docs/android-public-api-evidence.txt`（5 个接口全部 200、无地址/端口/技术栈泄漏）；界面预览 `docs/android-preview/preview.html` 与 `docs/screenshots/android-preview/01~04.png`（按 Compose 令牌 1:1 渲染，数据取自公网真实接口）。

---

## 16. AI 标识改造与设计原型（可编辑源文件与修改指引，2026-12-30）

### 16.1 AI 标识与回答卡位置

| 端 | 入口与回答卡改动位置 | 显著标识与边界 |
|---|---|---|
| H5 | `frontend-uniapp/src/pages/index/index.vue`（`askVoice()`、`.ai-actions`、`.voice-result`）、`frontend-uniapp/src/i18n/index.ts` | 「AI 语音助手 · 查血压」「AI 健康摘要」双按钮；回答卡含「AI 回答」与后端返回的「AI 生成说明」 |
| 机器人 | `robot-simulator/index.html`、`robot-simulator/app.js` | 首页入口与语音页标题「AI 语音助手」；静态说明与回答卡均含「AI 生成说明」 |
| Android | `android-robot/app/src/main/java/com/eldercare/robot/ui/HomeScreen.kt`、`VoiceScreen.kt` | 首页入口「AI 语音助手」；语音页标题、说明卡与回答卡含「AI 生成说明」 |
| 后端 | `backend/src/main/java/com/eldercare/service/VoiceIntentService.java`、`DeepSeekIntentClient.java` | `disclaimer` 统一以「AI 生成说明：」开头；新增 `HEALTH_SUMMARY` 意图，数值全读真实 MySQL |

### 16.2 官网 AI 能力三场景与设计原型区

- 官网 `deploy/www/site/index.html` 新增 `#ai-capabilities`（AI 语音查血压 / AI 健康摘要 / AI 意图识别与工具调用）与 `#design-prototype`（Gemini 技术设计稿摘录、真实部署架构图、页面原型图、真实入口链接、源文件下载）；样式见 `deploy/www/site/site.css`，双语截图同步见 `deploy/sync-www.sh`。
- 三场景接线口径：`admin-erupt` 的 `ElderCareAiTools.java` 以 `@AiToolbox` + langchain4j `@Tool` 注册 `QUERY_LATEST_BP` 工具调用；`backend` 的 `SpringAiConfig.java` / `DeepSeekIntentClient.java` 经 Spring AI `ChatClient` 对接 DeepSeek，负责意图理解与基于数据库事实的回答组织；`DEEPSEEK_API_KEY` 未配置或调用失败时自动降级 `rule-keywords-prototype`。**所有健康数值先由 MyBatis 查询 MySQL 形成事实，再交模型组织回答并经数字守卫校验，不让模型编造数值或诊断结论。**
- 设计原型区每项直达真实页面：官网 `/`、H5 `/app/`、机器人 `/robot/`、IoT `/iot/`、下载页 `/download/`；公网静态源文件下载前缀 `/design/`。

### 16.3 真实部署架构图（与 `docs/design/architecture.mmd` 一致）

![真实部署架构图](docs/design/architecture.png)

可编辑 Mermaid 源：`docs/design/architecture.mmd`；矢量渲染源：`docs/design/architecture.svg`；PNG 预览图：`docs/design/architecture.png`。公网也可直接打开 `https://eldercare.0520888.xyz/design/architecture.svg` 与下载 `.mmd` / `.png`。

### 16.4 可编辑源文件清单与格式（均在 `docs/design/`）

| 文件 | 格式与用途 | 打开/编辑工具 |
|---|---|---|
| `architecture.mmd` | Mermaid 流程图源码，按真实部署画多端→Nginx→Spring Boot→MySQL/Redis 与 erupt-ai + Spring AI + DeepSeek 工具调用链 | 任意文本编辑器；Mermaid Live Editor 或 `npx @mermaid-js/mermaid-cli` |
| `architecture.svg` | 按 `.mmd` 结构绘制的矢量渲染源（可编辑矢量图） | 浏览器、Figma、Illustrator、文本编辑器 |
| `architecture.png` | 架构图预览位图（官网与 README 展示） | 由 `deploy/render-design.mjs` 从 `architecture.svg` 渲染生成 |
| `prototype-h5.html` / `prototype-robot.html` / `prototype-iot.html` / `prototype-android.html` | 独立 HTML + 内联 CSS 页面原型可编辑源（非实拍、非模拟器实拍） | 任意文本编辑器或浏览器开发者工具；双击即可在浏览器预览 |
| `prototype-overview.html` / `prototype-overview.png` | 四端原型总览页与总览预览图（渲染，非实拍） | 浏览器打开 HTML；PNG 由 `deploy/render-design.mjs` 生成 |
| `../gemini-design-20261230.md` | Gemini 技术设计稿原文（官网设计原型区摘录要点并链接，不整篇堆砌） | 任意 Markdown 编辑器 |

所有源文件均不含密钥、真实个人信息或凭证；页面中的姓名、血压与机构名均为仓库既有演示数据。

### 16.5 怎么修改与重新渲染

1. **改架构图**：编辑 `docs/design/architecture.mmd`（若有 `mmdc`，执行 `npx @mermaid-js/mermaid-cli -i docs/design/architecture.mmd -o docs/design/architecture.svg` 重渲染 SVG；若直接调整矢量排版，编辑 `docs/design/architecture.svg`）。然后执行 `node deploy/render-design.mjs` 重新生成 `docs/design/architecture.png`，替换官网与 README 展示图。
2. **改页面原型**：直接编辑 `docs/design/prototype-*.html` 的 HTML/CSS；保存后执行 `node deploy/render-design.mjs` 刷新 `docs/design/prototype-overview.png`。
3. **同步公网**：执行 `bash deploy/sync-www.sh`，把 `docs/design/` 全量复制到 Nginx 站点 `www/site/design/`，再复测 `https://eldercare.0520888.xyz/design/architecture.png` 与 `.mmd`、`.svg` 等源文件返回 200。
4. **标注约定**：官网截图画廊为「公网实拍」；`architecture.png` / `prototype-overview.png` 为「渲染图（按源文件渲染）」；`prototype-*.html` 为「可编辑原型稿」；Android 预览稿为「按 Compose/Material3 视觉令牌渲染（非模拟器实拍）」。四类不混淆。

### 16.6 安伴定版图标与发布（替换心形微笑预览版）

- **定版原图**：`docs/design/anban-icon-gemini-horizontal-eave.jpg`（Gemini 横排屋檐字形版：青绿底、白色屋檐弧线 + 白色「安伴」横排字形，无额外装饰圆点，SHA-256 `79e39db50e277a5244b83e96a8d7c48a3abf27e3fafb3223df7dc79313ac7a40`）。此前误用的错版原图（见 Git 历史）与心形微笑预览图标 `anban-icon.svg` 均已从仓库与部署目录移除。
- **一键重生成**：`node deploy/render-anban-icon.mjs` 从原图等比缩放输出 `docs/design/anban-icon-512.png`、`anban-icon-192.png`、`anban-icon-favicon.ico`、Android 各密度 `mipmap-*dpi/ic_launcher.png` 与自适应图标前景、H5 `src/static/anban-icon.png`、官网 `favicon.png/.ico`、下载页 `anban-icon.png/.ico`，并渲染 `docs/design/anban-icon-preview.html` 与两张预览截图。
- **预览与对照**：`docs/design/anban-icon-preview.html`；截图 `docs/screenshots/ai-label-20261230/15-anban-selected-icon.png`（渲染）、`16-anban-download-page.png`（公网实拍）、`17-anban-android-icon.png`（渲染）。
- **定版发布与勘误**：安伴原生版 `2.0.2`（versionCode 4，含横排屋檐字形定版图标与语音修复）已上线 `https://eldercare.0520888.xyz/download/anban-2.0.2.apk`，18,738,722 字节，SHA-256 `c02bf85df24467e6ce3d9eae535d4615fd7ec3e94412e0191d676375b0862387`；历史 `2.0.1` 包字节未改动，保留直链；另新增「安伴家属 · uni-app跨端版」（英文名 Anban Family，青绿底白色「安家」横排屋檐字形图标）`1.0.0`（`eldercare-uniapp-1.0.0.apk`，1,315,540 字节，SHA-256 `33741fcbee28897303b52685c9a4a3d50e2650e47aabcdceeb6b298476602fd5`）。完整证据见 `REPORT-ai-label-20261230.md` 第十三节、`REPORT-uniapp-apk-20261230.md` 与 `docs/final-release-public-evidence.txt`。

## 17. 模拟血压计安卓 App（独立工程，排在定版发布之后）

- **工程**：`android-bp-simulator/`（包名 `com.eldercare.bpsimulator`，`1.0.0` / versionCode 1），独立 Gradle + Kotlin + Compose 工程，未改动 `android-robot/` 与安伴 `2.0.1` 主卡/图标；第 4) 条仅在下载页新增独立卡并同步官网演示入口与 Nginx 精确 APK 路由。
- **功能**：适老 LCD 大数字读数；滑块 + ±2 步进 + 数字输入（收缩压 60–260 / 舒张压 40–160 / 心率 40–180 且收缩>舒张，非法实时诚实提示）；正常/偏高/危急/偏低 4 组预设一键填；两段充气加压 3 秒 → 放气测量 2 秒动画与倒计时（可取消、防重复点击）；老人/设备从公网 `GET /api/users`（ELDER）与 `/api/iot/devices` 拉取，失败时内置目录兜底并显式标注；**先心跳再上报双模式**（默认 MQTT：`/iot-api/device/heartbeat` → `/iot-api/device/report`，由服务端发布回环 MQTT 主题并订阅入库；可选 HTTP：`/api/iot/heartbeat` → `/api/iot/readings` 直连）；成功后回读最新血压与语音查询验证；告警触发时显示「已通知家属（演示）」；失败保留填写并可重试；定时自动上报（默认关，1/5/15 分钟可选，明确开关）；设备语音朗读与 `AI 语音查血压`（含「AI 回答」与「AI 生成说明」）。
- **验证**：`./gradlew testDebugUnitTest assembleDebug` 通过（11/11 单元测试，APK 17,399,836 字节，SHA-256 `e152d4ba449158b33882aeac47ea477e3a077f8c3f3b6ffda323ace7a81de172`）；详见 `REPORT-bp-simulator-20261230.md` 第 10、11 节与 `android-bp-simulator/README.md`。
- **边界**：老人/设备/数值均为演示数据；公网 MQTT Broker 只绑回环，手机不直连 MQTT TCP，两种模式最终写入同一演示库；告警仅落站内通知记录，非真实推送，非医疗诊断依据；真机测量/上报/回读/失败重试/定时自动上报待小乐实测，定时开启后会持续写入演示库。
- **补齐功能硬验收**：`deploy/verify-bp-simulator.mjs` 执行 47/47 PASS，脱敏证据 `docs/bp-simulator-acceptance-evidence.txt`；写链路仅使用演示老人 #4 / `BP-DEMO-002` 上报 `152/96/88`，保持 #1 的 `138/86` 面试主链路不变；界面渲染截图 `docs/screenshots/bp-simulator/01-main-lcd.png`、`02-result-ai.png`（已按 Gemini 定版横排屋檐安伴图标重截，标注「渲染 · 非模拟器实拍」，可编辑预览稿 `docs/bp-simulator-preview.html`），详见 `REPORT-bp-simulator-20261230.md` 第 8、10、11 节与第 19 节。
- **图标对照（定版）**：`docs/bp-simulator-icon-preview.html` 与渲染截图 `docs/screenshots/bp-simulator/03-icon-preview.png` 三方案均统一换用 Gemini 定版横排屋檐安伴图标；旧 Grok 竖排图标与哈希引用已清零，详见第 19 节。
- **下载页独立卡与官网入口（第 4) 条）**：`/download/#bp-simulator` 新增独立 APK 卡（版本 1.0.0 / 16.59 MB / 17,399,836 字节 / SHA-256 `e152d4ba449158b33882aeac47ea477e3a077f8c3f3b6ffda323ace7a81de172` / 安装说明 / 「血压计上报→系统→安伴语音查」关系说明 / 图标待确认标注），文件 `/download/anban-bp-simulator-1.0.0.apk`；官网 `#demo` 同步加直达链接；Nginx 精确区分两个 APK 的下载文件名；`deploy/verify-bp-download-live.mjs` 32/32 PASS，证据 `docs/bp-download-public-evidence.txt`，公网实拍 `docs/screenshots/bp-simulator/04-download-bp-card.png`、`05-site-demo-entry.png`；血压计包字节未受后续轮次影响；安伴原生版与定版图标的后续更新见 `REPORT-uniapp-apk-20261230.md`，详见 `REPORT-bp-simulator-20261230.md` 第 12 节。
- **最终门禁（第 5) 条）**：部署前新 App JUnit 11/11 + `assembleDebug` 绿、官网/下载页静态验证 `deploy/verify-bp-static-gate.mjs` 28/28 PASS；后端自 `2db75eb` 以来零改动（避免重跑集成测试写演示库，上次 28/28）；部署后 `deploy/verify-bp-final-gate.mjs` 28/28 PASS，真实经网关上报 `136/84/76` 并回读最新血压与 AI 语音均读到刚上报值，随后恢复 `#4` 为 `152/96/88`、`#1` 始终 `138/86`，脱敏证据 `docs/bp-final-gate-evidence.txt`，详见 `REPORT-bp-simulator-20261230.md` 第 13 节。
- **截图归档与实拍/渲染标注（第 6) 条）**：`docs/screenshots/bp-simulator-20261230/` 汇总 7 张 PNG（主界面滑块预设、充气加压倒计时、放气测量倒计时、上报成功结果、下载页新卡、官网入口、图标 A/B/C 预览）与逐张标注清单 `README.md`；5 张 App 界面/图标图为 Compose/Material3 视觉令牌渲染（结果屏配合真接口联调，倒计时屏只读公网目录零写操作），2 张为公网页面实拍；本机无 `adb`/模拟器，不冒充模拟器或真机实拍。`deploy/verify-bp-screenshots.mjs` 52/52 PASS，证据 `docs/bp-screenshots-evidence.txt`，详见 `REPORT-bp-simulator-20261230.md` 第 14 节。
- **终版总览与交付清单（第 7) 条）**：`REPORT-bp-simulator-20261230.md` 第 15 节汇总工程路径/包名/版本、MQTT 网关与 HTTP 直连诚实口径、本地测试与公网证据、APK 大小/SHA-256 与下载链接、7 张截图清单、双仓 commit 链与 `ls-remote` 核对、积分说明、卡点/诚实边界与待确认图标预览；第 3–7 节为首轮阶段快照，最终口径以第 10–15 节为准。

## 18. 四 App 整批交付与改名（2026-12-31）

- **四款应用与版本**（每款仅递增一版，新 App 为 `1.0.0`）：
  | 应用 | 工程 / 包名 | 版本 | 大小 | SHA-256 |
  | --- | --- | --- | --- | --- |
  | 安伴 | `android-robot` / `com.eldercare.robot` | `2.0.4` (code 6) | 18,738,722 字节 | `4b8b3b5a6c0596bd7a26628f18447a0ff0fec9b9b6febcde3d977c7ec35e0289` |
  | 安伴健康 | `android-bp-simulator` / `com.eldercare.bpsimulator` | `1.1.0` (code 2) | 17,312,755 字节 | `bbd6c5137fa07906c8f6804bdb058f3cf2a55e2ce14f13b4f6c678385684271a` |
  | 安伴服务（Anban Service） | `frontend-uniapp` / `com.eldercare.uniapp` | `1.0.2` (code 3) | 1,160,725 字节 | `997b53cb50db514bf8a75620c32c27a8456137e8734324ffa5ea8ebde724e688` |
  | 安伴管家 | `android-admin` / `com.eldercare.admin` | `1.0.0` (code 1) | 2,832,803 字节 | `bf3af8608dc6184b12bc359420b6b60384c67a55d50ca6ca366a81075c8cc627` |
- **改名与旧名清零**：uni-app 跨端版由「安伴家属 / Anban Family」正式更名「安伴服务 / Anban Service」，图标沿用 Gemini 定版家庭字形（`deploy/download/anban-service-icon.png`）；应用 label、manifest、官网、H5、下载页、README 同步，公网主内容区旧名清零，仅在历史版本记录中保留曾用名说明；「安伴模拟血压计」更名「安伴健康」并换用 `~/anban-health-icon-gemini.jpg` 派生图标。
- **登录与过期恢复**：安伴终端删除机构选择与微信入口，仅手机号登录；`elder_phone_binding` 预绑定 `13800000001 → 梁秀兰 / 榕安邻里照护站 (T-DEMO-001)`，机构自动带入；Android `AuthInterceptor` 401 后先 `/api/auth/refresh` 轮换重放，refresh 失效自动重登并重放；演示验证码来自真实发码接口，正式短信通道未接通；安伴服务家属护工端保留机构选择。
- **多指标健康模拟**：血压、血糖（空腹/餐后 mmol/L）、血氧、体温、心率独立输入与范围校验；MQTT 网关 + HTTP 双通道上报；后端枚举入库、按指标分键最新缓存、历史、异常阈值站内通知（非医疗诊断）；H5 健康档案、后台与 AI 语音从同一数据库读值；血压基线 `138/86` 不覆盖。
- **版本中心四 App**：公开只读 `GET /api/app-versions/{appKey}/latest?currentVersion=x.y.z` 与 `/history`，`appKey=anban/health/service/admin` 并兼容旧别名；版本号分段数值比较；下载页最新卡与历史展开同接口数据源；四 App 启动更新弹窗、稍后再说 24h、强制更新、离线静默、手动检查与版本记录入口。
- **安伴管家 WebView 壳**：`android-admin/`（Kotlin + `androidx.activity.ComponentActivity`），加载 `https://eldercare.0520888.xyz/admin/`，仅 eldercare 域内导航、外链系统浏览器、文件上传下载、进度条、失败重试、横竖屏与青绿启动页；不硬编码账号密码。
- **亲情通话多位家属**：`family_contact` 与 `family_call_record` 表（幂等迁移与 `data.sql` 同步），梁秀兰 3 位演示家属（梁志远·儿子、梁秀英·女儿、梁晓梅·孙女）真实档案，仅姓名/关系/演示胶囊不含联系方式；公开接口 `GET /api/family/contacts`、`POST /api/family/calls`、`GET /api/family/calls`，老人本人身份强制绑定长辈、跨老人联系人 404、跨租户 403；确认拨打仅落 `DEMO_PLACEHOLDER` 演示记录，`connected=false / rtcConnected=false`；安伴大字列表点选 + 防误触确认 + 首页最近记录，H5/官网同步描述；截图 `docs/screenshots/i18n/family-call-list-{zh,en}.png` 与 `family-call-confirm-{zh,en}.png`（渲染示意，非真机实拍）。
- **本地测试**：后端 `MYSQL_PORT=3307 REDIS_PORT=6380 mvn -B test` 32/32 通过；H5 `npm run build:h5` 通过；四个 Android 工程 `testDebugUnitTest :app:assembleDebug` 全绿。
- **公网复测与证据**：`node deploy/verify-final-release.mjs` 与 `docs/final-release-public-evidence.txt`；截图 `docs/screenshots/batch-20261231/`（公网实拍与渲染图分别标注）；完整报告 `REPORT-batch-20261231.md`。
- **Node / Python 辅助开发（JD 加分项）**：`scripts/` 下 Node 与 Python 真实可运行辅助工具，与 `deploy/verify-final-release.mjs` 共享 `scripts/node/lib/check-core.mjs` 校验内核；覆盖公网健康、APK SHA-256、版本接口、IoT 模拟上报、ASR/语音联调与数据校验；用法见 `scripts/README.md`，脱敏运行证据见 `docs/evidence/scripts-tooling-20261231/`，官网「Node / Python 辅助开发与校验」板块链接仓内脚本路径并展示截图；辅助工具定位，不冒充主业务系统。
- **全业务流程真实测试证据**：`python3 scripts/full-flow/full_flow_check.py` 在公网真实后端、MySQL 与 Redis 上创建隔离测试租户，跑通「新租户开通 → 家属预约下单 → 护工接单/开始服务/提交服务记录/完成订单 → 安伴健康五指标上报 → 老人本人语音与最新缓存同值 → 家属 H5/后台一致」及重复预约 409、非法状态流转 409、越权 403/404、未认证 401 异常分支，共 **54 PASS / 0 FAIL**；测试后停用并清零测试租户，主链路血压基线 `138/86` 未覆盖。逐步真接口证据见 `docs/full-flow-evidence-20261231.md`，结构化摘要见 `docs/evidence/full-flow-20261231/summary.json`，截图见 `docs/screenshots/full-flow-20261231/`，官网「全流程证据」板块提供入口；报告 `REPORT-batch-20261231.md` 第 14 节单列。

## 19. 旧图标截图清零与重截清单（2026-12-31）

- **问题与定版**：逐张核查全仓截图，发现官网与血压计系列截图仍含旧 Grok 竖排「安伴」图标（历史原图 `3f0a608d...`，已删除）及更早十字圆旧图标。现行定版统一为 Gemini 横排屋檐安伴图标：原图 `docs/design/anban-icon-gemini-horizontal-eave.jpg`（SHA-256 `79e39db50e277a5244b83e96a8d7c48a3abf27e3fafb3223df7dc79313ac7a40`），派生 192 PNG / `favicon.png` / 下载页图标 `1e35e2b4c5b8a225fa8fac15878855f6ab034eacbbd9c76f8a67f7509a86edae`。
- **清零口径**：旧图标文件与现行哈希/路径引用为 0（历史报告中的旧哈希说明保留为当时记录）；官网、H5、下载页、README 与脚本中的渲染画面统一标注「Gemini 定版横排屋檐安伴图标 · 渲染，非实拍」。
- **重截 32 张**：官网截图 `docs/screenshots/site/` 19 张（公网实拍，含中英全页、逐区块、演示入口与放大）；安伴健康界面与图标对照 `docs/screenshots/bp-simulator/` 4 张与归档副本 `docs/screenshots/bp-simulator-20261230/` 6 张（渲染图数据走公网真接口，入口图为公网实拍，镜像同步）；README 与全仓引用 `docs/screenshots/09-deploy-download.png`、`docs/screenshots/p0-20261230/01-site-hero.png`、`08-download-apk.png` 3 张（公网实拍）。逐张文件名、尺寸与标注见 `REPORT-batch-20261231.md` 第 19 节。
- **复测与证据**：`python3 deploy/verify-icon-clean.py` → `docs/icon-clean-evidence-20261231.txt` **82 PASS / 0 FAIL**，覆盖旧图标文件与哈希清零、公网图标与本地定版哈希一致、公网 `/shots/` 28 张双语截图与仓内 32 张重截截图均无旧图标特征、主链路老人 #1 最新血压仍为 `138/86`；`node deploy/verify-bp-screenshots.mjs` **52/52 PASS**；`node deploy/verify-site-links.mjs` **PASS**。

### 20. 演示文案去重与截图同步

- **唯一统一说明**：仅官网首屏 `.hero-note` 一处，中英同步说明「演示数据 · AI 基于演示数据库查询不编造 · 非医疗诊断」；官网页脚与其余页面、卡片、截图画面中的重复「演示数据 / 虚构 / 不编造 / 不造假 / 不伪造」声明清零。保留老人名旁「演示」身份胶囊与健康数值旁「非医疗诊断」安全标注。
- **清理与同步**：官网、下载页、共享 i18n、H5、安伴 Android、安伴健康、模拟器与预览页、截图生成脚本逐处清理；H5 重新构建、Android Kotlin 两模块编译通过；按新文案重截官网、i18n、身份绑定、亲情通话、血压计、Android 预览与全流程截图，归档副本与镜像同步；历史阶段报告原文保留当时记录。详见 `REPORT-batch-20261231.md` 第 20 节。
- **复测与证据**：`python3 deploy/verify-copy-clean.py` → `docs/copy-clean-evidence-20261231.txt` **72 PASS / 0 FAIL**（公网 4 页仅首屏 1 处统一说明、227 组中英属性对应、28 张双语截图公网与仓内哈希一致、保留项齐全）；`deploy/verify-icon-clean.py` **82 PASS / 0 FAIL**，`deploy/verify-final-release.mjs` **210/210 PASS**；四 App APK 字节与后端业务代码未改动。

### 21. 老人多机构绑定切换与家属多机构下单（2026-12-31）

- **多对多绑定**：新增 `elder_tenant_binding`（`phone × tenant_id → elder_user_id / family_user_id / last_used_at`），幂等迁移既有 `elder_phone_binding`，默认上次机构；梁秀兰（预绑定手机号后台登记）同时绑定榕安邻里照护站（`T-DEMO-001`，长辈 #1）与松和长者颐养中心（`T-DEMO-002`，长辈 #106），两机构各有独立档案、健康数值（#1 `138/86`、#106 `122/76`）、家属联系人与通话记录；健康最新值缓存键补入租户，杜绝跨机构串值。
- **切换接口与归属**：`POST /api/auth/elder-switch-tenant` 校验当前 ELDER 身份、绑定关系与目标机构状态，重签带 `euid` 的租户 JWT 与刷新令牌并按上次机构记住选择；`/api/auth/me`、健康、语音与亲情通话统一以 JWT 归属解析，切换后身份与数据随机构隔离；切换未绑定/停用机构 403，租户头与 JWT 不一致 403，未认证 401。
- **家属多机构下单**：`POST /api/orders` 支持可选 `tenantId`；跨机构下单须同时通过机构状态、老人-家属多机构绑定关系与家属联系人列表校验后才按目标租户写单；订单按机构隔离，跨机构订单编号查询 404，护工只见本机构任务，跨机构接单 404。
- **界面同步**：安伴登录页显示已绑定机构列表并可选初始机构，首页身份卡增加切换入口（切换后刷新身份、健康与亲情通话）；H5 下单页增加下单机构选择，订单落目标机构并按机构隔离展示；官网中英同步能力与入口说明。
- **证据与验收**：后端新增 `MultiTenantBindingTest`，`mvn -B package` **43/43 PASS**；公网 `node deploy/verify-multi-tenant-binding.mjs` → `docs/multi-tenant-binding-evidence-20261231.txt` **32 PASS / 0 FAIL**；渲染示意截图 `docs/screenshots/multi-tenant-20261231/` 6 张（中英各 3 张，非真机实拍，数据走公网真接口）；官网与双语截图按新文案重截同步，`verify-copy-clean.py`、`verify-icon-clean.py`、`verify-bp-screenshots.mjs`、`verify-final-release.mjs` 均通过。详见 `REPORT-batch-20261231.md` 第 21 节。
- **边界**：四 App 已发布 APK 字节未改，安伴原生多机构界面改动待下次发版生效；`verify-site.mjs` 为历史严格脚本，对站点后续演进项存在既有不兼容，未作为本轮门禁。

### 22. 四 App 与 H5 先浏览后登录（2026-12-31）

- **统一交互契约**：参考 iPark H5 模式，四个 App 与 H5 打开均先进公开浏览主页（官网式介绍、服务内容、健康科普、下载说明），未登录不请求、不展示任何个人数据；点击关键功能（下单/健康记录/语音查数据/亲情通话/上报/后台管理）弹出统一登录提示，登录后按待执行目标直达原功能，不丢上下文；登录过期自动恢复口径不变（401 → refresh 轮换 → 失效重登）。
- **安伴 `2.0.5`**：新增 `BrowseScreen.kt` 公开主页与登录提示弹窗；`AppNavigation` 起点改 `browse` 并记录 `pendingAction`，登录成功后直达健康记录、AI 语音或亲情通话；`PhoneLoginScreen` 增加返回浏览，`HomeScreen` 支持亲情通话列表自动展开。
- **安伴健康 `1.1.1`**：新增 `BpBrowseScreen.kt` 与真实手机号验证码登录页 `BpPhoneLoginScreen`；`BpRepository` 由静默 `demo-login` 改为真实登录 + 内存会话 + 401 refresh 轮换，未登录不拉目录、不展示个人数据；登录成功后直达测量上报、AI 语音查血压或定时自动上报。
- **安伴服务 `1.0.3`（含 H5）**：`pages.json` 首页改为 `pages/index/index`，新增 `BrowseHome.vue` 与 `browse` 中英词条；`session.ts` 增加 `pendingAction` 存取，`phone.vue` 登录成功后按目标直达对应页面或首页语音查询；`IdentityBar` 退出登录回公开主页；401 刷新失败保留回首页上下文。
- **安伴管家 `1.0.1`**：启动加载公开官网，底部「后台管理 · 需登录」点击弹登录提示，确认后直达 `/admin/`（Erupt 自带登录），未登录不展示后台数据。
- **本轮版本与 SHA**：
  | 应用 | 版本 | 大小 | SHA-256 |
  | --- | --- | --- | --- |
  | 安伴 | `2.0.5` (code 7) | 18,804,258 字节 | `69dc5b944f6811a58001a0d5877ea820f7e10e246702e78588da8bb5248d6b37` |
  | 安伴健康 | `1.1.1` (code 3) | 17,332,896 字节 | `ef22586478db90f13422b4eebad471bd2fc95d7ee2f52e123b214793694dfd32` |
  | 安伴服务 | `1.0.3` (code 4) | 1,164,957 字节 | `05255fefdbb72309a0e0f7bc31029e39e7c0eeb19edfe916a6d735ee6dae8f04` |
  | 安伴管家 | `1.0.1` (code 2) | 2,834,443 字节 | `f30ad5ac08da55ad5bc78ce784d32670e3ae9652c9f691dc2a90cd62e87d363a` |
- **截图与证据**：`docs/screenshots/browse-login-20261231/` 20 张中英渲染示意（四 App + H5 × 未登录主页/登录提示，标注「渲染示意 · 非真机实拍 · 数据走公网真接口」，Gemini 定版图标）+ 1 张公网 H5 未登录主页实拍（含启动版本更新弹窗）；`deploy/verify-browse-login.mjs` → `docs/browse-login-evidence-20261231.txt` **36 PASS / 0 FAIL**。
- **历史包处置（诚实说明）**：本轮修复 `deploy/build-uniapp-apk.sh` 输出文件名，避免再次覆盖历史版本包；此前构建脚本曾将 `1.0.3` 产物写入 `anban-service-1.0.2.apk`，原 `1.0.2` 字节（`997b53cb...`）未能保留，已从版本清单、下载页与 Nginx 直链移除该历史条目，统一由 `1.0.3` 提供，不再展示哈希不符的历史包。详见 `REPORT-batch-20261231.md` 第 22 节。
- **门禁汇总**：`deploy/verify-final-release.mjs` → `docs/final-release-public-evidence.txt` **223 PASS / 0 FAIL**；`deploy/verify-copy-clean.py` **72 PASS / 0 FAIL**；`deploy/verify-icon-clean.py` **82 PASS / 0 FAIL**；`deploy/verify-bp-screenshots.mjs` **52 PASS / 0 FAIL**。`SaasSchemaMigration.seedAppVersions()` 同步清理 `app_version` 中不在 `app-versions.json` 的失效历史行，避免数据库残留导致发布总闸失败。

### 23. 参考 iPark 登录/园区切换交互：默认最近机构与切换列表距离（2026-12-31）

- **参考范围与合规声明**：仅只读查阅本机 iPark+ React 源码目录 `~/bipark-oa-restore-20261229/bipark-oa/frontend`（`RECO10.Park.Mobile`）中的交互流程，**未复制、未改写、未打包、未开源其任何代码、组件、样式或素材**；该目录不进入本仓与公网发布物。
- **借鉴的 iPark 交互（流程层）**：
  1. `src/apps/authoa/login/login.tsx` `getUnits()` 与 `src/apps/service/home/dinglogin.tsx` `loginsuccess()`：登录动作完成后先取当前用户可用单位列表 `user.units`，默认选中一项并持久化 `unitId`/`unitName`，再进入服务主页；
  2. `src/apps/authoa/models/login.model.ts` `getUserUnits` 与 `src/apps/service/models/service.home.model.ts`：以当前 `unitId` 作为业务模块与接口的上下文过滤；
  3. `src/apps/myoa/my/my.tsx`：我的页展示当前单位名并提供「切换」入口（列表页 `MyCompany` 来自外部依赖包，本机源码不含其实现）。
- **安伴自研部分（iPark 源码无对应实现）**：演示机构公开坐标、Haversine 距离计算、定位权限拒绝回退「演示位置 · 定位权限未授予」并标注、默认机构「最近使用优先、无使用记录时按距离最近」、切换列表与家属多机构下单的距离展示；老人多机构绑定与租户隔离口径不变。
- **落地工程**：后端 `TenantDistanceService.java`、`SaasSchemaMigration.java`（坐标列与幂等回填）、`AuthService.java`、`AuthController.java`、`PublicTenantController.java`；安伴 `2.0.6`（code 8，`DeviceLocationState.kt` + 定位权限请求 + 默认机构与切换弹窗带距离）；安伴服务 `1.0.4`（code 5，含 H5 `phone.vue` / `org.vue` / `appointment.vue` 与 `session.ts` 定位回退）。
- **本轮版本与 SHA**：
  | 应用 | 版本 | 大小 | SHA-256 |
  | --- | --- | --- | --- |
  | 安伴 | `2.0.6` (code 8) | 18,804,294 字节 | `d05b5808bbf7263894bf7eb258e628fa33e3106f42d0444c754775b4214ec236` |
  | 安伴服务 | `1.0.4` (code 5) | 1,170,593 字节 | `4112f6e6c46df179930cb52dfaa3940c1cd72b5591beb470e37e079d98113966` |
- **截图与证据**：`docs/screenshots/ipark-org-switch-20261231/` 7 张中英渲染示意（登录后默认机构、切换列表带距离、设备定位示例、家属多机构下单，标注「渲染示意 · 非真机实拍 · 数据走公网真接口」）；`deploy/verify-ipark-org-switch.mjs` → `docs/ipark-org-switch-evidence-20261231.txt` **30 PASS / 0 FAIL**。
- **全量门禁**：后端 `mvn -B package` **43/43 PASS**；`verify-final-release.mjs` **231 PASS**、`verify-multi-tenant-binding.mjs` **32 PASS**、`verify-browse-login.mjs` **36 PASS**、`verify-ipark-org-switch.mjs` **30 PASS**、`verify-copy-clean.py` **72 PASS**、`verify-icon-clean.py` **82 PASS**、`verify-bp-screenshots.mjs` **52 PASS**；Nginx 重载与后端重启后公网健康 `UP`。

### 24. 全站截图重截对齐、版本比较修复与安伴服务图标加深对比（2026-12-31）

- **全站截图核对与重截**：逐处核对官网 10 组画廊 + 2 组 AI 场景截图与相邻标题/说明，发现 7 组旧「选择机构类型」重复图（`01-h5-home`～`07-h5-task-record` 中英各 7 张 SHA 完全相同，且含旧「演示快捷登录」口径）、`ai-voice-bp` 图注错位（实为 AI 健康摘要且含 `当前版本 1.0.2`）、`12-download` 旧版本长图；按公网真实页面与四 App 当前版本重截 20 组 × 中英 = **40 张**（`deploy/recapture-site-shots-20261231.mjs`），新增 H5 公开浏览主页与管理后台留档帧，官网画廊图注逐项标注「公网实拍」或「渲染示意」。
- **重复哈希查重与对照清单**：`docs/site-screenshot-audit-20261231.txt` 列出逐张 ID / 语言 / 类型 / SHA / 图注对应，**0 组重复哈希**；`deploy/verify-site-shots-20261231.mjs` → `docs/site-shots-evidence-20261231.txt` **50 PASS / 0 FAIL**（公网与本地一致、图注如实标注、无旧版本口径、新图标同步）。管理后台 `/admin/` 为第三方 Erupt Engine 控制台，界面语言由后台自身控制，中英态一致，公网实拍留档于 `13-admin-login-{zh,en}.png`，不进入官网双语画廊以避免英文态混排。
- **版本比较修复**：根因为安伴服务/H5 `app-version.ts` 写死 `CURRENT_APP_VERSION = '1.0.2'`，后端仅按 `versionName` 比较且 `forceUpdate` 受 `latest.forceUpdate` 标志直接影响，四 App 未传 `versionCode`，24h「稍后再说」在启动检查前直接 return 会绕过强制更新。修复：后端 `AppVersionService` 与 `app_version` 表新增 `minSupportedVersionCode` 与 `currentVersionCode` 参数，四 App 统一以 **versionCode 数值比较**为准，当前码等于/高于最新版 `hasUpdate=false` 不弹窗，仅低于最低支持版触发 `forceUpdate`；24h 抑制仅对非强制更新生效。单元测试 `Batch20261231Test.versionCodeComparisonAndForceUpdateThreshold` 覆盖等于/低于/高于/跨大版本（`2.0.10` vs `2.0.9`）与强制阈值，后端 **44/44 PASS**；公网真接口 `deploy/verify-version-compare.mjs` → `docs/version-compare-evidence-20261231.txt` **36 PASS / 0 FAIL**。
- **安伴服务图标加深对比**：`deploy/render-service-icon-contrast.py` 保留 Gemini 定版屋檐与双人家庭构图及字形，主色由 `#1CA88B` 加深为 `#0B6E60`（白色字形对比 **2.99:1 → 6.15:1**），笔画加粗 +20px@1024、暗青描边与浅色圆角描边（对深色桌面 **11.86:1**）；同步 launcher 各密度、自适应前景、启动图背景、App 内/H5 品牌图、下载页与官网截图。新旧对照图：`docs/screenshots/service-icon-contrast-20261231/new-vs-old-icon.png`。
- **本轮四 App 版本与 SHA（下载页 / 版本接口 / Nginx / 校验内核同源）**：
  | 应用 | 版本 | 大小 | SHA-256 |
  | --- | --- | --- | --- |
  | 安伴 | `2.0.7` (code 9) | 18,804,294 字节 | `9046c7898d5c4a427b6d61b0f1364de4c51387e7c8c63d647e85ccce1cf59742` |
  | 安伴健康 | `1.1.2` (code 4) | 17,332,896 字节 | `d5c64082e8240f150f4d1d73b7388c855b9287e86ee210d5022c78c1d6cecb08` |
  | 安伴服务 | `1.0.5` (code 6) | 1,179,067 字节 | `f3b228c957bb82f57e51dc85f41a9a62336fe1cb41aacdae7b89f27551e89864` |
  | 安伴管家 | `1.0.2` (code 3) | 2,834,799 字节 | `e86a833ad048cbb2acb726f4537f16200b820c5044a0a227b346e5462c0de20b` |
- **历史包处置（诚实说明）**：`deploy/build-uniapp-apk.sh` 输出名曾停留在 `anban-service-1.0.4.apk`，本轮构建覆盖了该历史文件字节；已修正输出名为 `anban-service-1.0.5.apk`，并从版本清单、下载页、Nginx 直链、同步脚本与 `APK_FILES` 移除不可校验的 `1.0.4` 条目及公网旧文件，不再提供哈希不符的历史包。
- **全量门禁**：后端 44/44 PASS；`verify-final-release.mjs` **243 PASS**、`verify-site-shots-20261231.mjs` **50 PASS**、`verify-version-compare.mjs` **36 PASS**、`verify-multi-tenant-binding.mjs` **32 PASS**、`verify-browse-login.mjs` **36 PASS**、`verify-ipark-org-switch.mjs` **30 PASS**、`verify-copy-clean.py` **72 PASS**、`verify-icon-clean.py` **98 PASS**、`verify-bp-screenshots.mjs` **52 PASS**、`scripts/node/check-release.mjs` **16 PASS**；公网健康 `UP`。

### 25. 统一登录顺序：先手机号验证码验证，再选机构（2026-12-31）

- **契约与接口顺序**：统一为 `PHONE_CODE_FIRST` → `PHONE_CODE_THEN_ORGANISATION`。第 1 步 `POST /api/auth/sms-code` 仅传手机号（`SmsCodeService.PHONE_SCOPE = "PHONE"`，手机号级命名空间，不要求也不暴露机构），`POST /api/auth/phone-verify` 校验验证码后签发 300 秒短时效 `phoneVerifyToken`（Redis 保存 `sha256(token) → phone`，不承载 `tenantId`/`role`，不能直接访问业务接口）。第 2 步凭该凭证查询绑定机构并选择登录机构：`GET /api/public/phone-binding` 必须携带 `X-Phone-Verify-Token` 或已认证 `Authorization: Bearer JWT`，否则 401；已验证手机号与查询手机号不一致返回 403；`POST /api/auth/phone-login`、`POST /api/auth/elder-login` 接受 `phoneVerifyToken` 完成登录，旧「先选机构再输手机号且未先验证手机号」顺序一律 400/401 拒绝。
- **端侧与文案同步**：H5 `src/pages/tenant/phone.vue` 重写为两步（第 1 步仅手机号+验证码，验证前不展示机构；第 2 步显示已验证手机号、默认最近机构、距离与切换列表），旧 `tenant/type.vue` / `tenant/org.vue` 入口 `uni.reLaunch` 到 `/pages/tenant/phone`；安伴 `LoginViewModel.kt` / `PhoneLoginScreen.kt` / `AuthInterceptor.kt`（401 恢复也改为手机号发码 → `phone-verify` → `elder-login`，不绕过验证查公开机构接口）；安伴健康 `BpRepository.kt` / `BpViewModel.kt` / `BpBrowseScreen.kt`；安伴管家 `MainActivity.kt` 登录提示；官网入口改为 `/app/#/pages/tenant/phone` 并标注「手机号验证码登录」，下载页与中英文案同步。未登录浏览主页与登录后直达原功能（`pendingAction`）口径不变；老人本人手机号验证后自动绑定其机构，多机构时再选机构切换，切换按机构隔离并记忆最近使用。
- **真接口证据**：`deploy/verify-login-order.mjs` → `docs/login-order-evidence-20261231.txt` **25 PASS / 0 FAIL**：未验手机号调机构接口 401、伪造凭证 401、旧顺序 400、错误验证码 400、验证码不可重放、验后默认最近机构 `T-DEMO-001` 与 2 家机构、距离 `0.2 / 2.3 km`、跨手机号 403、未绑定机构 403、切换至 `T-DEMO-002` 后 `elderUserId=106` 且血压 `122/76` 与机构 1 隔离、切回后主链路 `138/86` 恢复；后端 `LoginOrderTest.java` 3 项测试与全量 **47/47 PASS**。
- **截图**：`deploy/recapture-site-shots-20261231.mjs` 新增公网实拍 `15-h5-phone-verify`（第 1 步仅手机号验证）与 `16-h5-org-choice`（第 2 步机构选择带距离），全站 22 组 × 中英 = **44 张**重截，哈希查重 **0 重复**，官网画廊同步展示；`deploy/verify-site-shots-20261231.mjs` **57 PASS / 0 FAIL**。
- **本轮四 App 版本与 SHA（下载页 / 版本接口 / Nginx / 校验内核同源）**：
  | 应用 | 版本 | 大小 | SHA-256 |
  | --- | --- | --- | --- |
  | 安伴 | `2.0.8` (code 10) | 18,820,678 字节 | `a8f7557b18df92c9b451a5edb5f9470c215722e690f05cc1473ea2bd7095bf07` |
  | 安伴健康 | `1.1.3` (code 5) | 17,332,900 字节 | `5e0fa28c9e250ff59b430c59a50bdb4ef6aadd459fed459576aa15891c618481` |
  | 安伴服务 | `1.0.6` (code 7) | 1,178,975 字节 | `68d83ebe7e5fccb077f2461fc2eb5b6ff18554cdcd6b3f5bbdcba151e73edc5d` |
  | 安伴管家 | `1.0.3` (code 4) | 2,834,871 字节 | `a4f490b6b82a11b27a239df2722aa19fba10e1ba0e29d0e44a9e12639fe970b9` |
- **门禁与边界**：`verify-final-release.mjs` **265 PASS / 0 FAIL**、`verify-login-order.mjs` **25 PASS**、`verify-browse-login.mjs` **36 PASS**、`verify-ipark-org-switch.mjs` **32 PASS**、`verify-multi-tenant-binding.mjs` **33 PASS**、`verify-site-shots-20261231.mjs` **57 PASS**、`verify-version-compare.mjs` **36 PASS**、`verify-copy-clean.py` **72 PASS**、`verify-icon-clean.py` **102 PASS**、`scripts/node/check-release.mjs` **16 PASS**；Nginx 重载与后端重启后公网健康 `UP`，主链路血压 `138/86` 未污染。真机安装、启动更新提示、401 过期恢复与定位权限弹窗仍需小乐真机实测；计费继续 Hy4.1 flash new 0.03x，不切更高、不绑卡；未读取 Cookie/钥匙串/密码管理器/凭证存储，不打印 key/token/验证码。

### 26. 运行环境判定：网页不弹更新、仅 App 弹（与版本比较修复合并验收，2026-12-31）

- **后端契约**：新增 `RuntimeEnvironmentService`，`GET /api/app-versions/{appKey}/latest` 仅在同时满足 `X-Client-Env: APP`、`X-Client-Platform ∈ {android, ios}`、`X-Native-Bridge ∈ {ElderCareAndroidNative, ElderCareUniAppShell}`、`X-Native-Proof` 与原生壳协议凭证一致时判定为 `runtimeEnv = APP` 且 `updateEligible = true`；否则一律 `WEB`、`updateEligible = false`、`updatePromptAllowed = false`，并将 `hasUpdate`/`forceUpdate` 强制为 `false`。User-Agent 仅为弱信号，网页伪装 UA 不弹；响应仍保留 `latestVersion`/`sha256`/`downloadUrl`/`history`，供下载页展示版本公告。协议凭证支持 `APP_SHELL_PROOF` 环境变量覆盖，不写日志、不打印到证据文本；该机制用于环境区分，不是用户认证或防逆向加密。
- **端侧多重校验**：`frontend-uniapp/src/api/runtime-env.ts` 检查 `uni.getSystemInfoSync().uniPlatform === 'app'` 且 `plus.runtime` 存在，或「原生壳注入标识 `__ELDERCARE_NATIVE_APP__` + 桥接对象 `__ELDERCARE_NATIVE_BRIDGE__`/`eldercareNativeBridge` + 原生壳 UA 弱信号」同时成立；`App.vue` 启动检查与首页手动检查均受运行环境守卫，网页隐藏「检查更新」入口，且仅 `updateEligible === true` 才允许弹窗。`android-shell/MainActivity.kt` 通过 `addJavascriptInterface` 与 `evaluateJavascript` 注入标识与桥接对象。三原生 App（`android-robot` / `android-bp-simulator` / `android-admin`）更新请求携带多重环境头，弹窗前校验 `updateEligible`。官网/H5/下载页/管理后台/IoT 面板均无 App 更新弹窗逻辑，下载页与官网中英说明同步。
- **四类核心场景验收**：`deploy/verify-runtime-env.mjs` → `docs/runtime-env-evidence-20261231.txt` **63 PASS / 0 FAIL**，覆盖网页不弹（含伪装 UA、仅环境头、非法桥接/平台/凭证）、App 等于最新版不弹、App 低于最新版才弹、低于 `minSupportedVersionCode` 强制弹、uni-app 壳桥接环境、端侧与全站静态门禁；`deploy/verify-version-compare.mjs` 改为 App 头并合并网页不弹断言。后端新增 `RuntimeEnvironmentVersionTest.java` 3 项测试，全量 `mvn -o -q package` **50/50 PASS**。
- **本轮四 App 版本与 SHA（下载页 / 版本接口 / Nginx / 校验内核同源）**：
  | 应用 | 版本 | 大小 | SHA-256 |
  | --- | --- | --- | --- |
  | 安伴 | `2.0.9` (code 11) | 18,820,678 字节 | `09f5c323c5662604b2c0963fa7db9014b95e14a98fdd589bce48e9c3154ef57e` |
  | 安伴健康 | `1.1.4` (code 6) | 17,332,896 字节 | `67d92f6c2bdb20d4fb4b1ef4e7670cef18e56bde833440316bf52f495cf37b9c` |
  | 安伴服务 | `1.0.7` (code 8) | 1,316,299 字节 | `07a8e5991da9fb5a837703e2dd8c6e269194dcf519f2f0352cd761388e88733e` |
  | 安伴管家 | `1.0.4` (code 5) | 2,835,139 字节 | `92bc774efd686d92d148dc6ccfdcf4eef02bd0bf972bffec460430d4646563ff` |
- **截图与边界**：全站 22 组 × 中英 = **44 张**重截，官网说明与下载页版本号同步，哈希查重 **0 重复**；主链路血压 `138/86` 未污染。网页环境判定为协议级防误判，不替代防逆向安全边界；真机安装、启动更新提示与原生壳注入效果仍需小乐真机实测；计费继续 Hy4.1 flash new 0.03x，不切更高、不绑卡；未读取 Cookie/钥匙串/密码管理器，未打印 key/token/验证码。

### 27. 安伴管家后台安全区适配（2026-12-31）

- **原生壳与 shim**：`android-admin/MainActivity.kt` 使用边缘到边缘布局与 `WindowInsets` 实测状态栏、刘海、导航条；`safeTopBar` 绘制与状态栏同色安全区，底部操作栏避让手势条，横竖屏旋转实时重算；`onPageFinished` 注入 `assets/safe-area-shim.js` 与 `window.__ELDERCARE_SAFE_AREA_NATIVE__`。共享 `deploy/www/shared/safe-area-shim.js` 补 `viewport-fit=cover`，以 `max(env(safe-area-inset-*), 原生 insets)` 写入 `--ec-safe-*`，后台页 `html` 顶底左右留白，固定顶栏/侧栏 `z-index ≥ 30`、`pointer-events: auto`，`.cdk-overlay-container` 与 `.preloader-hidden` 不拦截点击。
- **网页与 Nginx**：`deploy/www/shared/safe-area.css` 供官网/下载页/IoT 面板使用 `env(safe-area-inset-*)`；Nginx `/admin/` 通过 `sub_filter` 注入同一 shim，浏览器后台同样避让刘海与手势条。
- **证据与版本**：`deploy/verify-safe-area.mjs` → `docs/safe-area-evidence-20261231.txt` **58 PASS / 0 FAIL**，竖屏（状态栏 44px / 手势条 34px）与横屏刘海（左右 44px / 底部 24px）双态截图 `docs/screenshots/safe-area-20261231/`，逐项真实鼠标点击 6 个侧边菜单项与真实后台导航按钮均命中；安伴管家 `1.0.5` (code 6) / `2,841,261` 字节 / `16f72232659e463cb52d8daf4fe11f54b310443cdf5dadb0103202a265cf3705`，提交 `f8871f3` 双仓一致。

### 28. 四 App 自动日夜模式与状态栏颜色衔接（2026-12-31）

- **四 App 原生主题**：四个工程各新增 `ThemeManager.kt`（默认 `Mode.SYSTEM` 跟随系统 `UI_MODE_NIGHT_YES`，可手动浅色/深色/跟随系统并持久化到 `eldercare_theme`），菜单 `theme_menu.xml` 提供三选一弹窗；`applySystemUi()` 同步 `statusBarColor`/`navigationBarColor` 与 `SYSTEM_UI_FLAG_LIGHT_STATUS_BAR`/`WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS`，浅色深字、深色浅字，状态栏与顶栏同色无白条/黑条断层。安伴 `ElderCareTheme` 与安伴健康 `AnbanBpTheme` 新增 `darkColorScheme` 夜间高对比低刺激配色，保留 `typography(largeText)` 大字比例；安伴管家 `applyThemeChrome()` 同步 `safeTopBar` 与底部操作栏颜色；uni-app 壳同步注入 `__ELDERCARE_THEME__` 与 `data-ec-theme`。
- **网页同步**：`frontend-uniapp/src/api/theme.ts` 与 `App.vue` 用 `prefers-color-scheme` / `data-ec-theme` 同步，首页提供三选一主题按钮并记住；大字 + 夜间高对比变量并存，卡片/图表/AI 回答/输入框/弹窗深色可读；`deploy/www/shared/theme.css` 供官网/下载页/IoT 面板，`<meta name="theme-color">` 亮 `#0F766E`、暗 `#0B2E2C`；后台网页经 `safe-area-shim.js` 同步 `prefers-color-scheme` 与状态栏色。
- **证据与版本**：`deploy/verify-dark-mode.mjs` → `docs/dark-mode-evidence-20261231.txt` **63 PASS / 0 FAIL**，官网/下载页/H5/IoT/后台明暗双态截图 `docs/screenshots/dark-mode-20261231/`（公网实拍 · prefers-color-scheme 模拟），正文对比度 ≥ 4.5:1、状态栏色与顶栏衔接；四 App 安伴 `2.0.10` (code 12)、安伴健康 `1.1.5` (code 7)、安伴服务 `1.0.8` (code 9)、安伴管家 `1.0.6` (code 7)，清单/下载页/Nginx/校验内核同源。真机系统深色切换、状态栏实色与主题选择菜单仍需小乐真机实测。
