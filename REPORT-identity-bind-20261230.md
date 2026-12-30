# 安伴角色混乱修复：老人本人身份与归属清晰化报告（2026-12-31）

> 面向 2026-12-31 13:00 面试演示交付。基线 `49fc479`（安伴原生版 2.0.2、安伴家属 1.0.0 已发布）；本轮所有改动攒批一次提交并双仓推送，未回退任何已有版本。

## 1. 结论

已按小乐批准的方案，将安伴终端改为**老人本人身份（ELDER）**，数据归属统一绑定到真实演示老人「梁秀兰」（`elder_user_id=1`，租户 `T-DEMO-001`，机构「榕安邻里照护站」），亲情通话对象由真实订单/预约关联查得「梁志远」（`family_user_id=2`）。首页身份卡、健康记录、亲情通话、AI 语音助手四页均写清归属，适老大字、不露技术字段、中英不混排（英文态同步）。后端新增独立老人登录与绑定查询约束，租户隔离与既有工作人员端接口/测试均未被破坏。

## 2. 根因与原归属实际是谁

- **原归属实际是谁**：数据层面一直绑定在梁秀兰身上。Android 端 `LoginViewModel` 登录时已按租户映射 `elderUserId`（`T-DEMO-001 → 1L`，`T-DEMO-002 → 101L`），`HealthRepository` 与 `VoiceRepository` 均用该编号调真接口；H5 端 `refreshTenantUsers()` 从 `/api/users` 按 `ELDER` 角色取得梁秀兰与家属梁志远。
- **根因**：身份展示口径与真实数据归属脱节。后端 `sys_account.role` 与 `demo_role` 均为 `STAFF`，Android `SessionManager.roleLabel` / `HomeScreen` 将角色显示为「服务站工作人员」，首页身份卡展示「租户类型／当前角色」等技术字段；三张入口卡只写「亲情通话／健康记录／AI 语音助手」，未说明老人姓名和通话对象。因此并非数据串号，而是「以工作人员身份展示、以老人数据查询」的口径混乱。
- **数据边界**：演示库 `sys_user` 只有 `name / role / contact_code / address / remark`，**没有亲属关系字段**。按要求「以真实数据为准不要编」，界面只标注「家属梁志远」，不编造「儿子／女儿」等关系；原需求举例「梁志锋」与本库真实姓名「梁志远」不符，已按真实数据更正。

## 3. 身份方案选择与理由

选择**方案一：改为老人本人身份（ELDER）**，不选「工作人员绑定一位老人」。

1. **数据模型最贴合**：`sys_user` 已有 `ELDER` 角色梁秀兰（id=1），`health_record`、`appointment`、`care_task`、`iot_device`、`notification` 全部以 `elder_user_id + tenant_id` 关联；无需新增 STAFF→ELDER 绑定表即可直接按老人本人身份查询。
2. **符合终端定位**：安伴是养老机器人终端（老人大字操作），默认应为老人本人视角；若保留「服务站工作人员」，与首页身份卡、适老交互及「老人本人使用」表达冲突。
3. **改动可控且不破隔离**：新增独立 `/api/auth/elder-login` 签发 `ELDER` JWT，保留 `/api/auth/phone-login` 与 `/api/auth/demo-login` 的 `STAFF` 口径供工作人员/H5 业务写操作与既有测试；`AuthFilter` 强制 JWT 租户与 `X-Tenant-Id` 一致，ELDER 只读且语音查询强制绑定老人。

## 4. 四页文案原文

### 4.1 Android 原生版（老人大字终端，中文）

| 页面 | 文案原文（真实数据填充后） |
|---|---|
| 首页身份卡 | 「我的身份」／「梁秀兰」＋演示胶囊「演示」／「所属机构：榕安邻里照护站」／「老人本人使用 · 演示数据」／「以上信息来自真实登录返回」 |
| 首页三入口 | 「打给家属梁志远」—「亲情通话 · 点击后需再确认一次，防止误触」；「梁秀兰的健康记录」—「查看梁秀兰最近血压与健康记录」；「AI 语音助手 · 查梁秀兰」—「查梁秀兰的健康数据 · AI 生成回答」 |
| 亲情通话弹窗 | 标题「要打给家属梁志远吗？」；正文「这是打给家属梁志远的演示入口，不会真的拨通电话。确认后仅展示防误触提示。」；确认反馈「已确认：打给家属梁志远的亲情通话为演示入口，未接通真实通话。」 |
| 健康记录页 | 顶栏「梁秀兰的健康记录」；「梁秀兰的最近一次血压」／「138 / 86 mmHg」／「测量时间：2026年12月30日 08:30」／「来源：演示数据」／「模拟测量·演示数据·非医疗诊断」；「梁秀兰的历史记录」 |
| AI 语音助手页 | 顶栏「AI 语音助手 · 查梁秀兰」；「这里查的是梁秀兰的健康数据：说出「帮我查一下上次量的血压」或「健康摘要」，也可以直接打字查询」；「AI 生成说明：回答由规则与关键词解析生成，数值来自梁秀兰的真实演示健康档案，非医疗诊断」；「梁秀兰的 AI 回答」；真接口回答「最近一次血压为 138 比 86 毫米汞柱，测量时间 2026年12月30日 08:30。」 |

### 4.2 H5（uni-app Vue3，中英同步）

- 中文身份条：「梁秀兰」＋「演示」／「所属机构：榕安邻里照护站」／「老人本人数据」；英文：`Liang Xiulan` + `Demo` / `Organisation: Rong’an Neighbourhood Care Station` / `Senior-owned data`。原「当前角色：工作人员」已移除。
- 中文健康/语音：「梁秀兰的健康记录」「梁秀兰的最近一次血压」「AI 语音助手 · 查梁秀兰的血压」「AI 健康摘要 · 梁秀兰」「梁秀兰的 AI 回答」「梁秀兰最近一次血压为 {sys} 比 {dia} 毫米汞柱，测量时间 {time}。」
- 英文同步：`Liang Xiulan’s Health Records`、`Liang Xiulan’s Latest Blood Pressure`、`AI Voice Assistant · Liang Xiulan’s BP`、`AI Health Summary · Liang Xiulan`、`Liang Xiulan’s AI Reply`、`Liang Xiulan’s latest blood pressure is {sys} over {dia} mmHg, measured at {time}.`
- 官网同步新增「身份归属」说明段，并更新助老机器人能力卡与首页/语音/机器人图注（中英双语，详见 `deploy/www/site/index.html`）。

## 5. 后端接口与真接口证据

- 新增 `POST /api/auth/elder-login`：复用演示租户目录与短信验证码校验，从 `sys_user` 查该租户 `ELDER` 档案，从 `service_order` / `appointment` 的 `family_user_id` 关联查家属，签发 `role=ELDER` 的 JWT 并返回 `elderUserId / elderName / familyUserId / familyName / identity=ELDER_SELF`。
- `GET /api/auth/me` 附带绑定档案；`/api/auth/refresh` 刷新后保持 `ELDER` 角色。
- `AuthFilter`：新增 `/api/auth/elder-login` 为公开端点；ELDER 仅允许 GET 与 `/api/voice/query`、`/api/voice/asr`，写操作 403；`X-Tenant-Id` 与 JWT 租户不一致 403。
- `HealthController` / `VoiceController`：ELDER 身份下强制以绑定 `elderUserId` 覆盖客户端入参，无法查询他人数据；租户隔离仍由 MyBatis-Plus `tenant_id` 过滤保证。
- **真接口证据（不打印令牌与验证码）**：
  - `POST /api/auth/elder-login` → `role=ELDER`，`identity=ELDER_SELF`，`elderUserId=1`，`elderName=梁秀兰`，`familyUserId=2`，`familyName=梁志远`，`tenantId=T-DEMO-001`，`tenantName=榕安邻里照护站`；
  - `GET /api/health/records?elderUserId=999&recordType=BLOOD_PRESSURE`（带 ELDER JWT）→ 返回 `elderUserId=1`，`systolic=138`，`diastolic=86`；
  - `GET /api/health/elder/4/latest-blood-pressure`（带 ELDER JWT）→ 返回 `elderUserId=1`，`138 / 86`；
  - `POST /api/voice/query`（`elderUserId=999`）→ `最近一次血压为 138 比 86 毫米汞柱，测量时间 2026年12月30日 08:30。`；
  - `POST /api/health/records`（写操作）→ 403；`X-Tenant-Id: T-DEMO-002` → 403；
  - `T-DEMO-002` 独立登录 → `elderUserId=101`，`顾秋兰`，家属 `顾明轩`，最新血压 `120 / 74`，无跨租户串号。

## 6. 测试数字

| 项目 | 结果 |
|---|---|
| 后端 `mvn -B test` | **29/29 PASS**（含新增 `ElderIdentityTest` 1 项，覆盖绑定、越权、语音、租户隔离；原有 28 项保持通过） |
| H5 `npm run build:h5` | **Build complete**（uni-app Vue3 5.42，36 个静态产物） |
| Android 原生版 `./gradlew :app:testDebugUnitTest :app:assembleDebug` | **BUILD SUCCESSFUL**（45 tasks；`testDebugUnitTest NO-SOURCE`，工程暂无 JVM 单元测试用例，未虚报用例数） |
| uni-app 壳 `bash deploy/build-uniapp-apk.sh` | **BUILD SUCCESSFUL**（33 tasks，H5 真构建内置 Android WebView 壳） |

## 7. 版本、图标与 SHA-256

| 应用 | 版本 / versionCode | 包名 | 字节数 | SHA-256 |
|---|---|---|---|---|
| 安伴原生版 | `2.0.3` / `5`（原 2.0.2 → +1） | `com.eldercare.robot` | 18,738,722 | `ed0545e3a52a8cbea0934e380e4e8e50cdb6b0da1e27f2ff4b949d0f4bfc6116` |
| 安伴家属 · uni-app跨端版（Anban Family） | `1.0.1` / `2`（原 1.0.0 → +1） | `com.eldercare.uniapp` | 1,158,829 | `462d0843a0a8b3176d3d2f1fe5c7e7cf280a20cb3c03c114f74067122e8ab2d7` |

- `aapt2 dump badging` 核验：原生版 `versionName='2.0.3' versionCode='5' application-label:'安伴'`；安伴家属 `versionName='1.0.1' versionCode='2' application-label:'安伴家属' application-label-en:'Anban Family'`。
- **图标核对与替换**：核对确认仓库原「安家」SVG 派生图（192 PNG `922f20a6...`）**不是**小乐定版 Gemini 图，已替换为 `docs/design/anban-family-icon-gemini.jpg`（SHA-256 `26d0f33c259e216b4c2f470e97699217e9a9a2a2cd2f616a7366d23702e00d3c`，青绿底白色屋檐与双人家庭字形）。`deploy/render-anban-family-icon.mjs` 以该 Gemini 图为输入派生 1024/512/192、下载页展示图、各密度 mipmap（48/72/96/144/192）与自适应前景；192 展示图 SHA-256 `51dedcc2c4006e05ab89b57180acc23d4c4107476ad617c4cd0c4dceaa307435`；APK 内 `res/mipmap-xxxhdpi-v4/ic_launcher.png` 哈希 `f769ca75...` 与本地派生一致。
- 另两张定版图已入仓备查：`docs/design/anban-guanjia-icon-gemini.jpg`（`a7042d73...`，安伴管家）、`docs/design/anban-health-icon-gemini.jpg`（`d820b7ec...`，与既有血压计图标同图）。按本条「管家打包作废」未打包管家 APK。
- 下载页新增历史版本链接（2.0.2 / 2.0.1 / 1.0.0）且原字节与哈希不变；模拟血压计卡片完整保留。

## 8. 部署与公网复测

- 部署：重启本地后端加载新版 jar，覆盖同步 `~/.eldercare-demo/www`，`deploy/nginx.conf` 新增 2.0.3 / 1.0.1 精确 APK 路由并 `nginx -t && -s reload`。
- 公网复测：`node deploy/verify-final-release.mjs` → **104/104 PASS**，覆盖官网 `/`、H5 `/app/`、下载页 `/download/`、`/api/system/health` 均 200；6 个 APK 直链字节数与 SHA-256 与本地及下载页标注三方一致；Gemini 定版图标哈希与原生版图标区分；老人本人身份真接口与官网/H5 归属文案一致。证据文件 `docs/final-release-public-evidence.txt`（脱敏，不含令牌、Cookie、验证码）。

## 9. 截图路径与标注

目录：`docs/screenshots/identity-bind-20261230/`

1. `01-home-identity.png` — 首页身份（梁秀兰＋演示胶囊＋榕安邻里照护站，三入口归属）
2. `02-health-records.png` — 健康记录（梁秀兰的健康记录，138/86 真接口数值）
3. `03-family-call.png` — 亲情通话（打给家属梁志远，防误触弹窗）
4. `04-voice-assistant.png` — AI 语音助手（查梁秀兰的健康数据，真接口回答）

四页均由 `deploy/capture-identity-bind-screenshots.mjs` 按 Android Compose/Material3 视觉令牌渲染，数据取自公网真接口，页面明示「渲染示意 · 非真机实拍 · 数据走真接口」；**不声称真机已验**。

## 10. 安全与积分边界

- 全程未读取浏览器 Cookie、钥匙串、密码管理器与凭证存储；未打印令牌、密钥、真验证码；本地后端测试仅通过项目既有 `deploy/verify.sh` 口径向进程注入运行参数，不读取、不打印其值。
- 计费：按小乐 2026-12-31 批准的延长额度，继续 Hy4.1 flash new 0.03x，未切更高费率、未绑卡；界面积分余额不可见，无法核实具体数值，不臆测。
- 工作区 2 个未跟踪 `.miora` 文件未动、未提交、未删除；APK 二进制与构建产物不进仓。

## 11. 提交与双仓核对

- 交付主提交：`939ca70618c1147f5988af4f22ab5e7bed940b71`（51 files changed：后端老人身份登录与绑定校验、Android 四页归属文案与会话、H5 中英同步、官网归属说明、Gemini 定版图标及多端派生、版本递增与下载页/Nginx/同步脚本、四页渲染截图、公网复测证据与报告主体）。APK 二进制、构建产物与 2 个未跟踪 `.miora` 文件均未进仓。
- 双仓推送：该提交与本节文档补记攒批后一次推送至 GitHub `origin`（`kekee0724/eldercare-saas-prototype`）与 Gitee `gitee`（`kekeeTop/eldercare-saas-prototype`）的 `main` 分支；`git ls-remote` 三方一致哈希见对话收尾汇报。

## 12. 待小乐真机复测项

1. 真机安装 `anban-2.0.3.apk`（原生版）与 `eldercare-uniapp-1.0.1.apk`（安伴家属），核对桌面名称、图标（原生「安伴」横排屋檐 vs 家属 Gemini 屋檐双人家庭）、英文系统下 `Anban Family` 标签。
2. 真机走「选择机构 → 手机号验证码登录」，确认首页身份卡显示「梁秀兰／演示／榕安邻里照护站」，不再出现「服务站工作人员」或租户类型等技术字段。
3. 真机点击「打给家属梁志远」确认防误触弹窗与反馈；点击「梁秀兰的健康记录」核对 138/86；进入「AI 语音助手 · 查梁秀兰」核对语音/文字查询与播报。
4. 真机切换至 T-DEMO-002（松和长者颐养中心），核对顾秋兰/顾明轩与 120/74 数据隔离；核对下载页下载安装包的 SHA-256 与页面标注一致。
