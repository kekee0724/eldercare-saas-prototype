# 安伴图标勘误、原生版 2.0.2 与 uni-app 跨端版 APK 发布报告（2026-12-30）

## 1. 结论与范围

本轮在基线 `290977b` 上完成两项派活的合并交付：

1. 将上一轮误用的错版图标全面替换为小乐选定的 **Gemini 横排屋檐字形版**，修正全部错误形态描述，安伴原生版由 `2.0.1`（versionCode `3`）递增至 `2.0.2`（versionCode `4`）并重新打包。
2. 将 `frontend-uniapp` 打包为可安装的 Android APK，下载页同时提供「安伴原生版」与「安伴家属 · uni-app跨端版」（英文名 Anban Family）并明确区分标注，保留原有「模拟血压计」独立卡与历史 `2.0.1` 直链。
3. 按小乐追加定名，将 uni-app 安卓版正式命名为「安伴家属」（Anban Family），图标改为本地原创绘制的青绿底白色「安家」横排屋檐字形，重新 `assembleDebug` 打包、更新下载页与公网证据（详见第 10 节）。

公网单入口 `https://eldercare.0520888.xyz/` 全量复测 71/71 通过，四个 APK 直链字节数与 SHA-256 均和本地源文件及页面标注三方一致。`2` 个未跟踪 `.miora` 文件未动、未提交。

## 2. 定版图标与多端派生

| 项 | 路径 | 校验 |
|---|---|---|
| 选定原图 | `~/anban-icon-gemini-correct-79e39db5.jpg` → `docs/design/anban-icon-gemini-horizontal-eave.jpg` | 1024×1024，371,436 字节，SHA-256 `79e39db50e277a5244b83e96a8d7c48a3abf27e3fafb3223df7dc79313ac7a40` |
| 512 PNG | `docs/design/anban-icon-512.png` | 223,754 字节，SHA-256 `f11ee636cbece3a13dc544bdd3d4bd6791727bd20bfe6fe06322cf3447908383` |
| 192 PNG 与站点/H5 图标 | `docs/design/anban-icon-192.png`、`deploy/www/site/favicon.png`、`deploy/download/anban-icon.png`、`frontend-uniapp/src/static/anban-icon.png` | 33,838 字节，SHA-256 `1e35e2b4c5b8a225fa8fac15878855f6ab034eacbbd9c76f8a67f7509a86edae` |
| favicon.ico | `docs/design/anban-icon-favicon.ico`、`deploy/www/site/favicon.ico`、`deploy/download/favicon.ico` | 781 字节，多尺寸集合 16/32/48/64/128 |
| Android 原生版图标 | `android-robot/app/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png`、`res/mipmap-anydpi-v26/ic_launcher.xml`、`res/drawable/ic_launcher_foreground.xml`、`res/drawable-nodpi/anban_icon_foreground.png`、`res/drawable-nodpi/anban_brand_mark.png` | 48/72/96/144/192 与 432×432 自适应前景均从新原图派生，前景 SHA-256 `8b1ec2c8a91589cc57489f03013c0052fd07894c2edb41bede9f6b30847ca9fa` |
| uni-app 跨端壳工程图标（安伴家属） | `frontend-uniapp/android-shell/app/src/main/res/mipmap-*dpi/ic_launcher.png` 与 `res/drawable/anban_family_foreground.png` | 由 `deploy/render-anban-family-icon.mjs` 从本地原创矢量 `docs/design/anban-family-icon.svg` 独立派生，青绿底白色「安家」横排屋檐字形，与原生版「安伴」图标明确区分；192 PNG / 下载页展示图 / xxxhdpi SHA-256 `922f20a67fb0014161e4d838808a143268c1a5e13f4f06f64e39f366084ca8e8`，自适应前景 SHA-256 `8d6c772e19a781675446b238a3adcc867343a984e91dedad02285a6e699c05e1` |
| 重生成脚本 | `deploy/render-anban-icon.mjs` | 一键重出全部派生图与预览截图，输入字段与哈希已同步更正 |
| 文案修正范围 | `README.md`、`REPORT-ai-label-20261230.md`、`REPORT-bp-simulator-20261230.md`、`docs/design/anban-icon-preview.html`、`docs/bp-simulator-icon-preview.html`、`deploy/render-bp-simulator-icon-preview.mjs`、`deploy/www/site/index.html`、`deploy/download/index.html`、`deploy/verify-bp-static-gate.mjs`、证据文件 | 全仓检索已无旧形态描述、旧哈希 `3f0a608d...` 与旧原图路径；历史轮次证据保留的旧图标哈希均标注「当时」并附现网新哈希对照 |

定版图标视觉特征：**青绿底、白色屋檐弧线 + 白色「安伴」横排字形**，无额外装饰圆点。所有派生图均由原图等比缩放生成，未重绘字形。

## 3. 本地构建与核验

| 验证项 | 命令 | 结果 |
|---|---|---|
| 后端测试 | `mvn -B test`（注入部署环境变量，不打印任何凭证） | `Tests run: 28, Failures: 0, Errors: 0, Skipped: 0`，`BUILD SUCCESS` |
| H5 构建 | `npm run build:h5` | `DONE Build complete` |
| 原生版 Android 构建 | `./gradlew :app:assembleDebug` | `BUILD SUCCESSFUL in 3s`（40 actionable tasks） |
| 原生版 aapt2 核对 | `aapt2 dump badging` | `package=com.eldercare.robot versionCode='4' versionName='2.0.2'`，`application-label:'安伴'`，`RECORD_AUDIO` 权限存在 |
| uni-app H5 构建 | `VITE_API_BASE_URL=https://eldercare.0520888.xyz/api npm run build:h5` | `DONE Build complete`，接口基址写入产物 |
| uni-app 壳工程构建 | `bash deploy/build-uniapp-apk.sh` → `./gradlew :app:assembleDebug` | `BUILD SUCCESSFUL`（33 actionable tasks） |
| 内置产物页面验证 | 本地 Python 静态服务映射 APK 内置 `assets/app/` 至 `/app/`，Chrome 无头模式打开 | DOM 正常渲染至「选择机构类型」首屏，标题、模块 JS、样式与图标全部加载；产物中接口基址为 `https://eldercare.0520888.xyz/api`，无 `127.0.0.1` 或 `localhost` |

## 4. APK 清单

| 版本 | 文件名 | 包名 / 应用名 | 版本 | 大小 | SHA-256 |
|---|---|---|---|---|---|
| 安伴原生版 | `anban-2.0.2.apk` | `com.eldercare.robot` / 安伴 | `2.0.2`（versionCode `4`） | 18,738,722 字节（17.87 MB） | `c02bf85df24467e6ce3d9eae535d4615fd7ec3e94412e0191d676375b0862387` |
| 历史版本（字节未改动） | `anban-2.0.1.apk` | `com.eldercare.robot` / 安伴 | `2.0.1`（versionCode `3`） | 18,732,654 字节 | `cc89c21cafbd1065c48e786ef37986b10068a04e02beb6c8eaadb8a4d8c7c923` |
| 安伴家属 · uni-app跨端版（Anban Family） | `eldercare-uniapp-1.0.0.apk`（文件名沿用既有下载链接，内容已按定名重打包） | `com.eldercare.uniapp` / 安伴家属（英文 Anban Family） | `1.0.0`（versionCode `1`） | 1,315,540 字节（1.25 MB） | `33741fcbee28897303b52685c9a4a3d50e2650e47aabcdceeb6b298476602fd5` |
| 模拟血压计（保留） | `anban-bp-simulator-1.0.0.apk` | `com.eldercare.bpsimulator` / 安伴模拟血压计 | `1.0.0`（versionCode `1`） | 17,399,836 字节（16.59 MB） | `e152d4ba449158b33882aeac47ea477e3a077f8c3f3b6ffda323ace7a81de172` |

安伴家属 · uni-app跨端版 APK 附加核验：

- `aapt2 dump badging`：`package=com.eldercare.uniapp versionCode='1' versionName='1.0.0'`，`application-label:'安伴家属'`，`application-label-en:'Anban Family'`，`launchable-activity label='安伴家属'`，具备 `INTERNET` 与 `ACCESS_NETWORK_STATE` 权限。
- `apksigner verify --verbose --print-certs`：`Verifies`，APK Signature Scheme v2 有效，1 个签名者（Android Debug 证书，SHA-256 `7abda8967facc3e0d27e2b163e9afac753b4ea6ccc8f9b55558aee913c503a06`）。
- `unzip -p APK res/mipmap-xxxhdpi-v4/ic_launcher.png` 的 SHA-256 为 `922f20a67fb0014161e4d838808a143268c1a5e13f4f06f64e39f366084ca8e8`，与「安家」字形 192 PNG 完全一致；与安伴原生版「安伴」图标（`1e35e2b4...`）明确区分。
- `unzip -l`：内置 `assets/app/` 共 36 个文件，含 `index.html`、`assets/index-CojKAbk5.js`、`static/anban-icon.png` 等；内置页面接口基址为 `https://eldercare.0520888.xyz/api`，无本机地址与端口。
- 名称同步位置：`frontend-uniapp/android-shell/app/src/main/res/values/strings.xml`（「安伴家属」）、`res/values-en/strings.xml`（`Anban Family`）、`AndroidManifest.xml`（`@string/app_name` 并注明英文名）、`frontend-uniapp/src/manifest.json`（`name` 为「安伴家属」，`description` 注明英文名 Anban Family 与「安家」图标）。
- 构建方式说明：`frontend-uniapp` 当前仅安装 `@dcloudio/uni-h5`、`@dcloudio/uni-mp-weixin`、`@dcloudio/uni-mp-alipay`，未安装 App 端编译器与原生插件链，因此采用「uni-app H5 真构建产物 + Android WebView 壳工程内置 assets」方案。壳工程以 `https://eldercare.0520888.xyz/app/` 为文档基址，静态资源从内置资产拦截返回，`/api/` 不拦截、同源访问公网后端，不写死本机地址与端口。这样保证 APK 内运行的是 uni-app 真实编译产物，而非静态快照或远程外壳。

## 5. 下载页与部署改动

- `deploy/download/index.html` 为「安伴原生版」`2.0.2` 与「安伴家属 · uni-app跨端版」（英文名 Anban Family）`1.0.0` 双版本区块，各自显示独立图标并标注应用名（含英文名）、图标形态、版本、大小、SHA-256、包名（debug 门控）、下载按钮、构建方式及区别一句话（原生版功能更全；安伴家属与家属护理端同源）。历史 `2.0.1` 以字节未改动的子链接与哈希保留；模拟血压计独立卡与安伴血压演示链路完整保留。
- 中英双语 `data-i18n` 共 80 组双语属性；技术字段（versionCode、精确字节数、包名、直链）保留 `data-debug-only` 门控（17 处）；二维码明确标注指向本下载页并可在双版本间选择。
- `deploy/nginx.conf` 新增 `anban-2.0.2.apk` 与 `eldercare-uniapp-1.0.0.apk` 精确附件路由，保留 `anban-2.0.1.apk` 与血压计路由；`nginx -t` 通过并热重载，仍仅监听 `127.0.0.1:18088`。
- `deploy/sync-www.sh` 改为从 `.runtime/apks/` 定向同步四个发布 APK，不再用 `android-robot/app/build/outputs/apk/debug/app-debug.apk` 覆盖下载目录，并加入历史 `2.0.1` SHA-256 红线断言，防止误覆盖。
- `deploy/www/site/index.html` 演示入口文案同步为双版本说明，图标原图链接更新为新文件名。

## 6. 公网复测证据

执行 `node deploy/verify-final-release.mjs`，输出 `docs/final-release-public-evidence.txt`（同步覆盖 `docs/anban-release-public-evidence.txt`），**71/71 PASS**：

- 页面与接口全 200：`/`、`/app/`、`/download/`、`/robot/`、`/iot/`、`/admin/`、`/api/system/health`、`/favicon.ico`、`/favicon.png`、`/app/static/anban-icon.png`、`/download/anban-icon.png`、`/download/anban-family-icon.png`、`/download/favicon.ico`、`/shared/i18n.js`、`/design/anban-icon-gemini-horizontal-eave.jpg`、`/design/anban-icon-512.png`、`/design/anban-icon-192.png`、`/design/anban-icon-preview.html`、`/design/anban-family-icon.svg`、`/design/anban-family-icon-512.png`、`/design/anban-family-icon-192.png`。
- 四个 APK 直链 200，`Content-Disposition` 与文件名一致，远端字节数与 SHA-256 与本地源文件及下载页标注三方一致（哈希见第 4 节）。
- 公网图标哈希与本地派生图一致：`/download/anban-icon.png`、`/favicon.png`、`/app/static/anban-icon.png` 均为 `1e35e2b4...`（「安伴」），`/download/anban-family-icon.png`、`/design/anban-family-icon-192.png` 均为 `922f20a6...`（「安家」），`/design/anban-family-icon-512.png` 为 `4cfa9738...`，`/design/anban-icon-512.png` 为 `f11ee636...`，`/design/anban-icon-gemini-horizontal-eave.jpg` 为 `79e39db5...`；已核对「安家」与「安伴」图标哈希不同，且均不是旧错图派生结果（`28be1922...`）。
- 页面文案与双语校验通过，下载页无本机地址与端口，官网不再引用旧原图路径。

## 7. 截图清单

目录：`docs/screenshots/ai-label-20261230/`（除注明外）

| 文件 | 内容 | 标注 |
|---|---|---|
| `15-anban-selected-icon.png` | 定版图标主视觉、多尺寸与多形态适配 | 渲染（原图缩放渲染，非真机实拍） |
| `08-anban-icon-preview.png` | 定版图标预览页 | 渲染 |
| `16-anban-download-page.png` | 公网下载页中文态 390×1500（安伴原生版 2.0.2 与安伴家属 · uni-app跨端版 / Anban Family 1.0.0 双版本卡片及各自图标） | 公网实拍 |
| `18-anban-dual-edition-download.png` | 公网下载页英文态双版本卡片（含 Anban Family 与 Anban Native Edition） | 公网实拍 |
| `19-anban-family-icon.png` | 「安伴家属」「安家」图标主视觉、与「安伴」原生版图标对照及各密度 mipmap | 渲染（本地 SVG 矢量原创绘制渲染，非真机实拍） |
| `20-anban-family-download-card.png` | 公网下载页「安伴家属」卡片局部（安家图标、名称、英文名、版本、大小、SHA256、构建方式） | 公网实拍 |
| `17-anban-android-icon.png` | Android 桌面图标与首页品牌行对照 | 渲染（按 Compose/Material3 视觉令牌） |
| `09-anban-android-home.png` | Android 安伴首页（新品牌角标） | 渲染（非模拟器实拍） |
| `10-anban-h5-brand.png` | H5 安伴品牌区与新图标 | 公网实拍 |
| `11-anban-site-brand.png` | 官网顶部品牌与首屏（新图标） | 公网实拍 |

同步更新：`docs/screenshots/android-saas-preview/06-home-tenant.png`（渲染，品牌角标替换为定版图标）、`docs/screenshots/i18n/12-download-zh.png`、`12-download-en.png`、`13-download-debug-zh.png`（均为公网实拍）。

## 8. 红线、积分与诚实边界

- 模型与计费：全程保持 `Hy4.1 flash new 0.03x`，未切换更高费率模型、未绑卡、未自行加码，未触发频控或上限；本轮无额外付费生成能力调用。WorkBuddy 界面显示的已消耗积分无法从工具侧读取，**不臆测具体数字**，请小乐在界面核对。
- 访问边界：禁止读取浏览器 Cookie、钥匙串、密码管理器与凭证存储；本地后端测试仅通过进程内环境变量注入部署参数，未打印、未记录、未入仓；证据文件不含令牌与真实个人信息。2 个未跟踪 `.miora` 文件未动、未提交、未删除。
- 派活口径冲突与处理：图标纠错派活要求原生版递增至 `2.0.2` 并更新下载页；另一派活要求「安伴原生版」`2.0.1` 字节不变。本轮按纠错要求主推 `2.0.2`，同时完整保留 `anban-2.0.1.apk` 原字节与页面标注哈希不变，并修正 `sync-www.sh` 防误覆盖，两个口径的实际字节均已核对一致。
- 真机边界：本机无 Android 系统镜像、AVD 与 `adb`，Android 界面与图标截图为视觉令牌渲染而非真机实拍；两个 APK 均未做真机安装实测，请小乐按安装步骤实测。
- 归档边界：模拟血压计上一轮归档截图保留为该轮历史实拍，本轮下载页新增双版本后未重截血压计归档图；其下载卡仍完整保留于现网下载页并通过哈希核验。

## 9. 提交与双仓核对

- 交付提交：`03ef6e086861c5423669258451caf84a5b454474`（68 files changed，包含定版原图与多端派生图标、修正文案、原生版 `2.0.2` 版本配置、uni-app 跨端壳工程、双版本下载页、Nginx 与同步脚本、截图及报告主体）。APK 二进制、构建产物与 2 个未跟踪 `.miora` 文件均未进仓。
- 双仓推送：该提交已分别一次推送至 GitHub `origin`（`kekee0724/eldercare-saas-prototype`）与 Gitee `gitee`（`kekeeTop/eldercare-saas-prototype`）的 `main` 分支；`git ls-remote` 核对本地 / origin / gitee 三方一致 `03ef6e086861c5423669258451caf84a5b454474`。
- 本节补记本身随后续文档同步提交推送，最终三方一致哈希见对话收尾汇报。

### 9.1 追加定名与「安家」图标提交（2026-12-30 深夜）

- 交付提交：`1429f4f87be149d8867f5667e5dbad2fcee80c32`（36 files changed：本地原创 SVG 与「安家」多端派生图标、安伴家属应用名与中英 Android 资源、manifest 同步、重打包下载页与说明、71/71 公网复测证据、截图及报告主体）。APK 二进制、构建产物与 2 个未跟踪 `.miora` 文件均未进仓。
- 该提交与本节补记合并攒批后分别一次推送至 GitHub `origin` 与 Gitee `gitee` 的 `main` 分支；最终 `git ls-remote` 三方一致哈希见对话收尾汇报。

## 10. 追加定名：「安伴家属 / Anban Family」与「安家」图标（2026-12-30 深夜追加）

- **定名**：小乐追加确定 uni-app 安卓版应用名称为「安伴家属」，英文名 **Anban Family**（下载页与 Android 英文资源均注明）。
- **图标原创绘制**：沿用安伴品牌青绿底 `#1FA88C`、白色屋檐弧线与横排粗圆字形风格，以本地矢量 `docs/design/anban-family-icon.svg` 原创绘制白色横排「安家」字形，与安伴原生版「安伴」字形图标明确区分。全程本地绘制与渲染，**未调用任何外部或付费图像生成能力**。
- **派生清单与哈希**：`docs/design/anban-family-icon-1024.png`（SHA-256 `fe4a29e39424308add4634be4ca8f25424c5ebc8b6853a208ba287112299812b`）、`anban-family-icon-512.png`（`4cfa9738481726dfc3ee08f33046f01c1bb62f78b1d69388bcbca33a77299aeb`）、`anban-family-icon-192.png` 与下载页展示图 `deploy/download/anban-family-icon.png` 及 `mipmap-xxxhdpi/ic_launcher.png` 均为 `922f20a67fb0014161e4d838808a143268c1a5e13f4f06f64e39f366084ca8e8`（16,301 字节）；自适应前景 `res/drawable/anban_family_foreground.png` 为 `8d6c772e19a781675446b238a3adcc867343a984e91dedad02285a6e699c05e1`；`ic_launcher_foreground.xml` 已指向该前景。各密度 mipmap 为 48/72/96/144/192。渲染脚本 `deploy/render-anban-family-icon.mjs` 独立管理家属版图标；`deploy/render-anban-icon.mjs` 已移除对壳工程的写入，避免后续重跑覆盖「安家」图标。
- **名称同步**：`values/strings.xml` → `安伴家属`；新增 `values-en/strings.xml` → `Anban Family`；`AndroidManifest.xml` 保持 `@string/app_name` 并注明英文名；`frontend-uniapp/src/manifest.json` 的 `name` → `安伴家属`，`description` 注明 Anban Family 与「安家」图标；下载页中英双语同步标注「安伴家属 · uni-app跨端版 / Anban Family · uni-app Cross-Platform Edition」。
- **重打包与核验**：重新 `bash deploy/build-uniapp-apk.sh`（`assembleDebug` 33 tasks 成功），产出 `1,315,540` 字节（1.25 MB），SHA-256 `33741fcbee28897303b52685c9a4a3d50e2650e47aabcdceeb6b298476602fd5`。`aapt2 dump badging` 确认 `package=com.eldercare.uniapp versionCode='1' versionName='1.0.0'`、`application-label:'安伴家属'`、`application-label-en:'Anban Family'`；APK 内 `res/mipmap-xxxhdpi-v4/ic_launcher.png` 哈希与「安家」192 PNG 一致；`apksigner` v2 签名有效；内置页面接口基址仍为 `https://eldercare.0520888.xyz/api`。
- **下载页与部署**：`deploy/download/index.html` 两个版本卡片各自显示独立图标并标注名称（含英文名）、图标形态、版本、大小、SHA-256、构建方式与区别；模拟血压计 / 安伴血压演示链路卡片完整保留；文件名 `eldercare-uniapp-1.0.0.apk` 沿用既有下载链接以避免旧链接失效，内容已按定名重打包。官网演示入口文案与 README 同步。
- **公网复测**：`node deploy/verify-final-release.mjs` 71/71 PASS，四个 APK 直链字节数与 SHA-256 三方一致，公网 `/download/anban-family-icon.png` 与本地「安家」192 PNG 一致且与「安伴」图标哈希不同。

## 11. Gemini 定版图标替换与版本递增至 1.0.1（2026-12-31）

- 小乐将三张 Gemini 定版图标传至 Mac，本轮核对发现仓库第 10 节的原创 SVG「安家」派生图（192 PNG `922f20a6...`）**不是定版 Gemini 图**，按「只核对名称图标是否为定版 Gemini 图，不是就换」执行替换。
- 定版原图入仓：`docs/design/anban-family-icon-gemini.jpg`（SHA-256 `26d0f33c259e216b4c2f470e97699217e9a9a2a2cd2f616a7366d23702e00d3c`，青绿底白色屋檐与双人家庭字形）；另入仓 `anban-guanjia-icon-gemini.jpg`（`a7042d73...`）与 `anban-health-icon-gemini.jpg`（`d820b7ec...`，与既有血压计图同图）备查，按本轮口径未打包安伴管家。
- `deploy/render-anban-family-icon.mjs` 改为以 Gemini 定版 JPG 为输入派生 1024/512/192、下载页展示图、各密度 mipmap 与自适应前景；192 展示图 SHA-256 `51dedcc2c4006e05ab89b57180acc23d4c4107476ad617c4cd0c4dceaa307435`，与安伴原生版图标 `1e35e2b4...` 明确区分，也不同于旧「安家」SVG 派生图。
- 名称与中英同步：`values/strings.xml` 保持「安伴家属」、`values-en/strings.xml` 保持 `Anban Family`、`AndroidManifest.xml` 保持 `@string/app_name`；`frontend-uniapp/src/manifest.json` 描述更新为 Gemini 定版屋檐双人家庭字形；下载页图标文案中英同步。
- 版本递增与重打包：`versionName 1.0.0 → 1.0.1`、`versionCode 1 → 2`（H5 manifest 100 → 101），`eldercare-uniapp-1.0.1.apk` 为 1,158,829 字节，SHA-256 `462d0843a0a8b3176d3d2f1fe5c7e7cf280a20cb3c03c114f74067122e8ab2d7`；`aapt2` 核验 label `安伴家属` / `Anban Family`，APK 内 xxxhdpi 图标哈希与 Gemini 派生一致。历史 `1.0.0` 字节与页面哈希不变并保留直链。
- 同步更新 `deploy/nginx.conf` 精确 APK 路由、`deploy/sync-www.sh`、`deploy/verify-final-release.mjs` 与 `deploy/build-uniapp-apk.sh`（过期 hash 文件移入临时备份而非批量删除）。公网复测结果与双仓提交见 `REPORT-identity-bind-20261230.md`。
