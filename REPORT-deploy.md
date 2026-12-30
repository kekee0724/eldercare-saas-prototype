# 智慧养老 SaaS 原型真实部署验收报告

执行日期：2026-12-30（Mac mini，macOS + Nginx 1.31.10 + Java 17 + Python 3.13）
验收基线：HEAD `4727d9a`（工作区干净，双仓 origin=GitHub kekee0724 / gitee=kekeeTop）
执行顺序：先完成生产级 SaaS 补齐与本地测试全绿，再执行真实部署与公网验证。

---

## 1. 公网链接与单入口路由

**公网入口**：https://eldercare.0520888.xyz/
Cloudflare Tunnel `mac-mini` 新增 1 条 Public Hostname：`eldercare.0520888.xyz → http://localhost:18088`；原有 `ssh` / `yudao` / `yudao-m` / `workbench` 四条路由保持不变（见 `docs/screenshots/cf-tunnel-routes.png`）。

| 路径 | 内容 | 公网状态 |
| --- | --- | --- |
| `/` | uni-app H5 真构建产物（同源 `/api`，JWT 自动演示登录） | 200，真实 MySQL/Redis 数据与血压 138/86 |
| `/api/` | 业务后端（JWT + Refresh + RBAC + tenant_id 强制过滤） | `/api/system/ping` 200、`/api/system/health` 200 |
| `/admin/` | Erupt 2.5.0 管理后台（`context-path=/admin`） | 200 登录页；未登录 `/admin/erupt-api/menu` 401 |
| `/iot/` | IoT 血压计控制面板静态页 | 200 |
| `/iot-api/` | IoT 面板设备接口（rewrite 为 `/api/*` 反代 18090） | 200 |
| `/robot/` | 机器人 Web 模拟器（`apiBase=/api`） | 200，后端已连接 |
| `/download/` | 原创 APK 下载页 + 直链 + 本地二维码 | 200；APK SHA256 与源文件一致 |
| `/download/qr.svg` | 指向公网 APK 直链的本地生成二维码 | 200 |

---

## 2. 端口表与回环隔离

| 服务 | 端口 | 绑定地址 | 保活 |
| --- | --- | --- | --- |
| Nginx 单入口 | 18088 | 127.0.0.1 | LaunchAgent plist + supervisor |
| backend | 8081 | 127.0.0.1 | LaunchAgent plist + supervisor |
| admin-erupt | 8083 | 127.0.0.1 | LaunchAgent plist + supervisor |
| IoT 模拟器 HTTP | 18090 | 127.0.0.1 | LaunchAgent plist + supervisor |
| IoT 模拟器 MQTT | 18830 | 127.0.0.1 | 随 IoT 进程 |
| MySQL | 3307 | 127.0.0.1 | LaunchAgent plist + supervisor |
| Redis | 6380 | 127.0.0.1 | LaunchAgent plist + supervisor |

`lsof -nP -iTCP -sTCP:LISTEN` 证据（`docs/deploy-curl-evidence.txt` §9）：上述全部监听均为 `127.0.0.1`，无任何 `*:port`。1883 与 8090 被既有回环 Python 进程占用，按要求未杀旧进程，IoT 模拟器改用回环 18090/18830。
公网非 443 端口探测：`https://eldercare.0520888.xyz:{8081,8083,3307,6380,18090,18830,18088}/api/system/ping` 全部返回 `000`（无路由/不可达）；公网仅 443 单入口经 Cloudflare Tunnel 到达 Nginx。

---

## 3. 保活方式

- **LaunchAgents（已安装）**：`~/Library/LaunchAgents/com.eldercare.{mysql,redis,backend,erupt,iot,nginx}.plist`（`KeepAlive=true` + `RunAtLoad=true`），以及 `com.eldercare.reset-demo.plist`（每天 00:10/06:10/12:10/18:10 仅重置 `T-DEMO-001` 演示数据）。配置入仓 `deploy/launchd/` 与 `deploy/install-launchd.sh`。
- **当前会话限制与等效保活**：本自动化会话向 GUI launchd `bootstrap` 返回 `5: Input/output error`（最小 `/bin/true` plist 同样失败，确认是会话环境限制而非 plist 错误，沙箱外及 osascript 亦同）。已启用 `deploy/supervisor.sh` 每 5 秒检查 6 个端口并拉起缺失服务；用户登录/重启后 LaunchAgents 自动接管。
- **自恢复验证证据**：`kill -TERM` backend 进程后 7 秒内 supervisor 自动拉起新进程并重新监听 `127.0.0.1:8081`；重启 Nginx 与 IoT 后同样自动恢复（`~/.eldercare-demo/logs/supervisor.log`）。
- **运行时凭据**：`~/.eldercare-demo/env`（0600，不进仓、不打印），随机生成 `JWT_SECRET` / `DEMO_ADMIN_TOKEN` / `PLATFORM_ADMIN_PASSWORD`；MySQL 真实口令已轮换为随机值，与仓内 CI/示例口令不同；Erupt 默认管理员密码已轮换，随机新密码仅存 `~/.eldercare-demo/admin-credentials.txt`（0600）。DeepSeek key 未配置，语音走规则关键词模式。

---

## 4. 生产级补齐与本地测试（部署前全绿）

| 清单项 | 状态 | 证据 |
| --- | --- | --- |
| 租户开通/停用 | 已实现 | `PlatformController` `/api/platform/tenants`；停用即吊销该租户 refresh token |
| JWT + Refresh 强鉴权 | 已实现 | `JwtService`（HS256）+ `AuthService`（PBKDF2 + Redis refresh 轮换） |
| RBAC | 已实现 | `AuthFilter.checkRbac` 四角色 + Erupt `DEMO_READONLY` 只读角色 |
| tenant_id 强制拦截器 + 越权测试 | 已实现 | JWT 绑定租户；`X-Tenant-Id` 不一致 403；跨租户按 ID 查询 404 |
| 操作审计日志与脱敏 | 已实现 | `sys_audit_log` + `AuditService` + `LogSanitizer`；关闭 MyBatis StdOutImpl |
| 数据隔离校验 / 健康检查 / 限流 | 已实现 | `/api/system/isolation-check`、`/api/system/health`、Nginx + Redis 双层限流 429 |
| 备份恢复说明 | 已实现 | `deploy/backup.sh` + `docs/backup-restore.md` |
| 演示租户与真实租户隔离 | 已实现 | `sys_tenant.is_demo`；重置脚本仅清 `T-DEMO-001` |
| 多区域容灾、SSO、真实短信/推送、生产 MQTT Broker | 未实现 | 已在 README §12.2 诚实标注 |

**本地测试结果（全部通过后才部署）**：
- `mvn -f backend/pom.xml test`：**18/18 全绿**（`ElderCareIntegrationTest` 11 / `ProductionSecurityTest` 6 / `RateLimitTest` 1）
- `mvn -f admin-erupt/pom.xml test`：**1/1 全绿**（Erupt AI 工具已适配 JWT 鉴权）
- `npm run build:h5`：构建成功，产物中无 `8081` 写死地址

---

## 5. 防滥用与隔离证据（脱敏，详见 `docs/deploy-curl-evidence.txt`）

- **未登录拦截**：`DELETE /api/users/1` 401、`PUT /api/users/1` 401、`GET /admin/erupt-api/menu` 401。
- **RBAC 越权拒绝**：仅 demo JWT 的 `DELETE /api/users/1` 403、`POST /api/platform/tenants` 403；错误管理令牌 401、有效管理令牌 200。
- **租户隔离防越权**：`JWT(T-DEMO-001) + X-Tenant-Id: T-OTHER` 访问 `/api/users` → 403；测试验证真实租户开通后可登录、看不到演示租户用户（按 ID 访问 404）、停用后 token 立即 403 且演示租户不受影响。
- **Erupt 只读限权**：demo 登录 `pass=true`，菜单仅 `$home,$manager,ElderCareProfileErupt`；业务档案查询 200（5 条）；访问系统用户管理 `EruptUser` 403。
- **网关限流 429**：连续 20 次写接口请求，`429 count=14`，响应头含 `Retry-After`；后端 `RateLimitTest` 亦验证 429。
- **CORS 白名单**：`Origin: https://eldercare.0520888.xyz` 返回 1 条 `Access-Control-Allow-Origin`；`Origin: https://evil.example.com` 返回 0 条 ACAO（网关隐藏了后端重复 CORS 头）。
- **安全头**：`X-Content-Type-Options: nosniff`、`X-Frame-Options: SAMEORIGIN`、`Referrer-Policy: strict-origin-when-cross-origin`、`Permissions-Policy`、`Content-Security-Policy`；`server_tokens off`。
- **APK 完整性**：公网下载 SHA256 `8df7150ca564ce6c90199ee685c4214791428d6728796a8aa6139944e5806738` 与源 APK 一致（5,888,873 字节，versionName 1.0.0，包名 com.eldercare.robot）。
- **演示数据重置**：手动执行 `deploy/reset-demo-data.sh`，演示租户行数回到 seed（sys_user=5, health_record=7, service_order=3, appointment=2, care_task=2），`T-PLATFORM` 真实租户未受影响。

---

## 6. app-down 查找与原创实现说明

只读核查确认本地存在 `/Volumes/software/workspace/WebProjects_/app-down`（瑞谷拜特 reco 系，React17 + antd-mobile5 + dva）：`src/apps/home/index.tsx` 下载首页含 Android APK 直链（`androidHref` + `download`）、`src/assets/ipark.apk` 内置包、`src/assets/images/exchange` 分步安装步骤图；同系另有 `appdown` / `appdown.zip` / `ReactProject/appdownabm`。
借鉴其信息结构（移动端下载首页 + APK 直链 + 分步安装图文），`deploy/download/index.html` 为本项目**原创实现**：原创 CSS/SVG 四步安装插画、本地生成的公网直链二维码（`deploy/download/qr.svg`）、SHA256 校验提示与演示账号说明，未复制任何公司代码或素材入开源仓。

---

## 7. Cloudflare Tunnel 结果

通过 Mac Chrome 已登录 GUI 操作（未读取 Cookie / 钥匙串 / 密码管理器 / 凭证存储，未输入或猜测密码），在 `Zero Trust → Networks → Tunnels → mac-mini` 新增路由 `eldercare.0520888.xyz → http://localhost:18088`。页面曾出现一次前端崩溃（代码 5），重载后完成；新增时曾误填子域名 `elderscare` 与缺协议 URL，已更正为 `eldercare` 与 `http://localhost:18088`。最终列表 5 条路由，原有 4 条未变。公网全链路 9 个路径全部 200。

---

## 8. Docker Compose 全栈入仓

`docker-compose.yml` + `deploy/docker/Dockerfile.{backend,admin,iot,nginx}` + `deploy/docker/nginx-docker.conf`：六服务（nginx / backend / admin-erupt / iot / mysql / redis），服务间用服务名通讯；MySQL/Redis/后端/后台/IoT 仅 `expose`，仅 nginx 绑定宿主 `127.0.0.1:18088`。Mac 本机无 Docker，已用 PyYAML 校验 YAML 语法与端口映射、人工核对 Dockerfile；未执行 `docker compose config` 实跑。

---

## 9. 本地 commit 列表与双仓 push 核实

本地攒批提交（禁止 GitHub/Gitee API 逐文件提交）：
1. `327eb74` feat(prod): tenant lifecycle, JWT+Refresh, RBAC, tenant_id guard, audit and rate limit
2. `70ff62e` feat(deploy): single-entry loopback gateway, keepalive, APK download page and compose stack
3. `4e1aaf0` docs: production checklist, public entry, screenshots and backup/restore guide
4. `257fddb` docs: add deployment acceptance report
5. `d676140` docs: MIT license, third-party notices and source attribution
6. `ae8fcc2` / `d1ab75b` / `eb63f52` feat(i18n): bilingual UI, per-page screenshots and localized download page
7. `f3b31b6` feat(live): verify public live operations and replace static snapshot links
8. `edbcf97` docs(deploy): update commit list with i18n and live verification
9. `3acc24f` feat(site): product landing page at / and migrate H5 to /app/ with bilingual parity
10. `c1dbc01` docs(deploy): record product site and /app/ migration commit
11. `46ff47a` feat(site): point all demo buttons to public deployment URLs and verify reachability
12. `4c60842` docs(deploy): record public demo button reachability verification
13. `0b646a4` fix(review): green CI, split health status, zoomable screenshots and MVP loop guard
14. `251580e` ci: expose surefire diagnostics as public annotations
15. `6868ce3` fix(ci): pin Asia/Shanghai timezone and make live checks repeatable
16. `4be955c` docs(review): record dual-review remediation and same-batch public evidence

双仓 push 核实：执行 `git push origin main` 与 `git push gitee main` 一次攒批推送后，以 `git ls-remote --heads git@github.com:kekee0724/eldercare-saas-prototype.git main` 与 `git ls-remote --heads git@gitee.com:kekeeTop/eldercare-saas-prototype.git main` 核实，两条远端 main 与本地 HEAD 一致（具体输出见最终回复）。

---

## 10. 积分与费率说明

- 费率约定：免费 **Hy4.1 flash** 优先，免费超频可用付费 Hy4.1 flash；积分上限 **100/天**，今日此前已用约 **50**，累计接近 **95** 立即停下报告；不绑卡、不开付费订阅。
- 实际消耗：本轮未调用视频/图像生成等付费生成能力，未发起任何付费订阅或额外计费生成；按任务预设「今日此前约 50」为基线，本会话以代码/部署/验收为主。当前工具环境**无账户积分余额查询接口**，因此不虚构精确数字；若按接近 95 阈值判断，需羊咩咩在控制台核对余额。未触发停报阈值（未调用付费生成）。

---

## 11. 遗留问题与诚实边界

1. **launchd bootstrap 限制**：当前自动化会话无法向 GUI launchd 域 bootstrap 新服务（I/O error 5），已安装 7 个 plist 并以 `deploy/supervisor.sh` 等效保活；用户登录/重启后由 LaunchAgents 接管。
2. **NAS 未部署**：UGOS 登录失效、无部署写权限；Mac 本机进程 + 全回环绑定 + 单入口网关达到等效隔离，compose 全栈入仓保证可迁移。
3. **既有端口占用**：8090 与 1883 被既有回环 Python 进程占用，按要求未杀；IoT 使用回环 18090/18830。
4. **DeepSeek key 未配置**：语音走规则关键词模式；设置 `DEEPSEEK_API_KEY` 即可启用意图分类。
5. **演示账号边界**：`demo / ElderDemo@2026`（H5 业务角色、Erupt 只读角色）与 `viewer / ElderView@2026`（后端只读）仅属演示租户 `T-DEMO-001`；Erupt 超级管理员与平台管理员密码仅存 0600 本地凭据文件，不进仓、不进报告。
6. **未实现生产项**：多区域容灾、SSO/二次验证、短信与真实 APP 推送、生产级 MQTT Broker、分布式限流。

---

## 12. 许可证合规核查（补充五）

- **授权边界**：经小乐授权必要时 clone 片段；MIT/Apache 可用并保留署名，GPL 只借思路不抄码，README 注明来源。
- **核查结论**：本仓库**未 clone、未复制、未改写任何外部源码**；`deploy/download/index.html`、SVG 插画与 `deploy/download/qr.svg` 均为原创实现，仅只读参考公司专有项目 `app-down` 的下载首页结构，未复制代码、APK 或安装步骤图。
- **本项目许可**：新增根目录 `LICENSE`（MIT）；新增 `docs/third-party-licenses.md` 登记 197 个运行时 Maven 工件与前端依赖的许可及署名；`README.md` 第 13 节列出来源与复用规则。
- **GPL 家族边界**：唯一强 copyleft 运行时依赖为 `com.mysql:mysql-connector-j:9.2.0`（GPL-2.0 with Universal FOSS Exception v1.0），以未修改的独立 JDBC 驱动二进制包引入，未复制源码；另有 Logback（LGPL-2.1-only）、jsqlparser（LGPL-2.1 OR Apache-2.0，按 Apache-2.0）、Jakarta Annotation/Transaction API（EPL-2.0 OR GPL-2.0+CPE，按 EPL-2.0）均为包管理器独立依赖。核心框架 Spring Boot / Spring AI / MyBatis-Plus / Erupt 为 Apache-2.0，Vue / Vite 为 MIT，uni-app 为 Apache-2.0，二维码构建工具 `qrcode` 为 BSD-3-Clause。

---

## 13. 国际化与逐页验收（补充六）

- **切换与默认**：全站业务界面默认中文，右上角「切换英文 / Switch to Chinese」一键切换；同源 `localStorage.eldercare_locale` 在 H5、机器人/语音页、IoT 面板、下载页之间同步，刷新与跨页保持。
- **普通文案无混排 + 技术专有名词、版本号/数字/单位保留原样**：中文态普通文案零拉丁字母，英文态零汉字；`Java`、`Spring Boot`、`MyBatis`、`MySQL`、`Redis`、`Android`、`uni-app`、`API`、`IoT` 等技术名称保留原文，不做生硬意译（补充十一，详见 §18）；版本号、数字与规格单位一律保留阿拉伯数字与原单位（`Spring Boot 3.5`、`Android 8.0`、`5.62 MB`、`6 小时`、`4 步`、`3 端`），不译中文数字（补充十二，详见 §19）。医学计量单位中文态为「毫米汞柱 / 次/分 / 毫摩尔/升」、英文态为 `mmHg / bpm / mmol/L`。后端中文演示数据与播报文本在前端按词条映射，语音页英文态由本地化模板生成播报，识别语言随 `zh-CN / en-US` 切换且仍调用真实后端。
- **技术字段门控**：正常态隐藏 API 路径、端口、MySQL/Redis/MQTT 状态、`requestKey`、用户/订单/设备编号、`source`、`intent/engine`、事件流、SHA256、包名、versionCode、账号密码；仅 `?debug=1` 或 `localStorage.eldercare_debug=1` 显示。
- **实现**：`frontend-uniapp/src/i18n/index.ts` + `components/LangToggle.vue` + 7 页；`deploy/www/shared/i18n.js`（Nginx `/shared/`、Docker 同步）；`deploy/nginx.conf`、`deploy/sync-www.sh`、`deploy/docker/*`；后端 `CORS_ALLOWED_ORIGINS` 增加回环同源以便本地验收（仍为精确白名单，无通配符）。
- **验收证据**：公网入口运行 `deploy/verify-i18n.mjs`，**13 页 × 中英 2 态 = 26 个页面状态全部就绪，0 违规**（自动扫描中文态普通文案拉丁字母、技术名意译黑名单、英文态汉字、debug 技术字段黑名单，含语音播报交互文本）；`?debug=1` 门控抽验通过。证据见 `docs/i18n-evidence.txt` 与 `docs/screenshots/i18n/`（27 张截图）。
- **诚实边界**：`/admin/` 为第三方 Erupt 技术后台、Android APK 内置原生界面未做双语；「全站」指全部业务 Web 入口。

---

## 14. 公网真实界面与真操作验收（补充七）

- **入口即真实系统**：https://eldercare.0520888.xyz/ 打开即产品官网（补充八新增），一键进入 `/app/` 即 uni-app H5 真构建产物，同源 `/api` 直连真实 Spring Boot 3.5 + MySQL 3307 + Redis 6380；`/robot/`、`/iot/` 同样默认同源调用真实后端，不存在静态快照冒充。README 顶部、§7、§8、§12.5.1 及 `docs/demo-script.md`、`REPORT.md` 中的旧只读快照链接已全部替换为该真实部署链接。
- **浏览器真点击验收（PASS）**：`deploy/verify-public-live.mjs` 经公网域名用无头 Chrome 真实操作三场景，证据 `docs/public-live-evidence.txt`：
  1. **下单**：H5 家属端点击「确认预约」→ `POST /api/appointments` 200 → 页面回执「预约成功：助浴护理 2026-12-31 14:00-15:00」，公网回读预约列表新增记录；另经公网 `POST /api/orders` 创建订单 #20 并 `POST /api/orders/20/status` 流转至 `ACCEPTED`，H5/API 回读一致。
  2. **语音**：机器人模拟器点击「语音助手」→「查询并播报」→ `POST /api/voice/query` 200 → 播报「最近一次血压为 152 比 96 毫米汞柱」，数值来自 MySQL 最新记录，非静态文案。
  3. **IoT**：IoT 面板点击「偏高 152/96/88」预设 →「开始测量并上报」（5 秒充气动画）→ `/iot-api/device/heartbeat` + `/iot-api/device/report`（MQTT）→ 后端写 MySQL + 刷新 Redis → 语音播报「152 比 96」+ 家属站内告警通知 `id=20` + 设备心跳 `online=true`，公网回读全部一致。
- **网络层证据**：证据文件第 4 节记录浏览器实际发出的 200 XHR/Fetch（`/api/auth/demo-login`、`/api/appointments`、`/api/voice/query`、`/iot-api/device/report` 等），证明前端与真实后端实时交互。
- **截图**：`docs/screenshots/11-public-live-h5-order.png`、`12-public-live-voice.png`、`13-public-live-iot.png`。
- **防滥用仍然有效**：公网可写但受 JWT + Refresh、RBAC、`tenant_id` 强制拦截、Nginx/Redis 双层限流与 CORS 白名单约束；未登录写 401、越权 403、连续写 429、恶意 Origin 无 ACAO（详见 §5 与 `docs/deploy-curl-evidence.txt`）。验收产生的重复预约已通过公网 `DELETE` 清理，演示租户每 6 小时自动重置。

---

## 15. 产品官网与业务端路径迁移（补充八）

- **官网首页 `/`**：`deploy/www/site/{index.html,site.css,site.js}` 实现产品介绍官网，含核心卖点 6 卡、功能矩阵 6 块、界面实拍 8 组（复用 `docs/screenshots/i18n/` 的中英双语截图，随语言切换）、岗位要求逐条对照 11 行、真实演示入口 6 张；复用 `/shared/i18n.js` 实现中英二选一、默认中文、普通文案不混排且技术专有名词保留原文、技术路径仅 `?debug=1` 显示；视觉规范与下载页、机器人、血压计操作台统一（主色 `#0f766e`、卡片圆角 `16px`、背景 `#f4f7f6`）。
- **业务端迁移 `/app/`**：`frontend-uniapp/vite.config.ts` 增 `base: '/app/'`、`src/manifest.json` 中 `h5.router.base` 由 `./` 改为 `/app/`，重建产物资源路径全部为 `/app/assets/*`；`deploy/nginx.conf` 与 `deploy/docker/nginx-docker.conf` 中 `/` 指向官网、`/app/` 指向 H5，`/admin/`、`/iot/`、`/robot/`、`/download/`、`/api/` 保持不变；`deploy/sync-www.sh` 与 `Dockerfile.nginx` 同步官网与 16 张双语截图。
- **真操作数据的单语兜底修复**：公网真操作写入的动态中文数据（如验收备注、通知正文）会破坏英文态单语与中文态无技术字段约束。已补齐 H5 与共享 i18n 词条，并对未登记中文值在英文态回退中性文案；IoT 面板通知正文改为从结构化数值本地化生成，并规范化 ISO 时间中的 `T` 分隔符，避免设备编号、协议名与原始中文正文露出。
- **验收结果**：
  - `deploy/verify-site.mjs` → `docs/site-evidence.txt` 与 `docs/screenshots/site/`（15 张）：官网中英两态桌面/移动端全页 + 6 区块 × 2 语言截图、品牌主色/圆角/零横向溢出/8 组双语截图加载/一键进 `/app/` 与跨页语言同步全部 **PASS**；
  - `deploy/verify-i18n.mjs` → `docs/i18n-evidence.txt`：**13 页 × 2 语言 = 26 态全部就绪、0 违规**（含官网 `/` 与 `/app/` 迁移后的 H5 7 页，debug 门控抽验通过）；
  - `deploy/verify-public-live.mjs` → `docs/public-live-evidence.txt`：`/app/` 迁移后 H5 真实预约下单、机器人语音、IoT 上报三项公网真操作仍全部 **PASS**，公网 `/`、`/app/`、`/api/`、`/admin/`、`/iot/`、`/robot/`、`/download/` 与官网双语截图全部 200。

---

## 16. 官网演示按钮真实部署地址与逐个公网可达性验收（补充九）

- **改造范围**：`deploy/www/site/index.html` 中全部演示入口按钮由相对路径改为绝对公网地址 `https://eldercare.0520888.xyz/...`，涵盖首屏「一键进入真实演示」、6 张演示入口卡片及页脚「下载安装」；站内锚点导航与品牌链接保持相对路径，页脚「开源仓库」保持 GitHub 仓库地址。中英两态按钮共用同一目标地址，技术路径小字仍仅 `?debug=1` 显示。
- **验证方法**：`deploy/verify-site-links.mjs` 通过无头 Chrome 访问公网首页 `https://eldercare.0520888.xyz/`，从真实 DOM 提取中英两态共 18 个按钮（各 9 个）的文案与 `href`；断言所有演示按钮均为 `https://eldercare.0520888.xyz/` 绝对地址（无相对路径、旧快照域名、本机地址）；对去重后的 6 个唯一地址逐个经 Cloudflare Tunnel 公网发起实际 HTTP 请求（跟随重定向），核验状态码、最终地址、响应类型、响应大小与真实内容标识。
- **逐个公网验证结果（全部 PASS，失败项 0）**：

| 演示按钮（中 / 英） | 真实公网地址 | HTTP | 响应类型 | 大小 | 内容断言 |
| --- | --- | --- | --- | --- | --- |
| 一键进入真实演示 / 立即进入 · Launch Live Demo / Open Now | `https://eldercare.0520888.xyz/app/` | 200 | `text/html` | 534 B | PASS（含 `/app/assets/` 与「智慧养老」H5 真构建标识） |
| 打开后台 · Open Console | `https://eldercare.0520888.xyz/admin/` | 200 | `text/html;charset=utf-8` | 49,257 B | PASS（Erupt 后台登录页） |
| 打开操作台 · Open Console | `https://eldercare.0520888.xyz/iot/` | 200 | `text/html` | 38,813 B | PASS（血压计操作台与 `iot-api` 同源调用） |
| 打开模拟器 · Open Simulator | `https://eldercare.0520888.xyz/robot/` | 200 | `text/html` | 9,968 B | PASS（助老机器人模拟器页面） |
| 前往下载 / 下载安装 · Go to Download / Download | `https://eldercare.0520888.xyz/download/` | 200 | `text/html` | 15,562 B | PASS（原创下载页与安装包直链） |
| 查看状态 · Check Status | `https://eldercare.0520888.xyz/api/system/health` | 200 | `application/json;charset=UTF-8` | 152 B | PASS（`code=0`、`status/mysql/redis` 均 `UP`，普通态无技术字段） |

- **证据与截图**：`docs/site-links-evidence.txt`（含逐项耗时、最终地址、按钮中英文案与内容断言）、`docs/screenshots/site/14-demo-links-zh.png`、`docs/screenshots/site/15-demo-links-en.png`（演示入口区块中英双态实拍）；复现命令 `/Users/xiaole/.nvm/versions/node/v22.23.2/bin/node deploy/verify-site-links.mjs`。
- **回归验收**：`deploy/verify-site.mjs` 官网中英两态/视觉规范 PASS；`deploy/verify-i18n.mjs` 全站 26 态中英单语保持 0 违规。

---

## 17. 演示站双审整改与同批验收（补充十）

审稿输入：`~/eldercare-ui-review/demo-review-gemini.md`（P0 口径同步、证据同批、CI 红叉、健康检查粘连、截图放大、状态中文、官网替代静态站）与 `~/eldercare-ui-review/demo-review-chatgpt.md`（真实 MVP 闭环：登录权限 / 预约接单记录写库 / Redis 防重 / 语音查同一数据跨端状态变化 / 409 与 403 证据）。两份审稿针对早期只读静态快照演示；本轮已按真实部署站逐条整改并给出同批公网证据。

### 17.1 Gemini P0 逐条对照

| 审稿项 | 整改与结果 | 证据 |
| --- | --- | --- |
| 口径与源码仓同步、官网替代静态站 | 公网 `/` 为中英双语产品官网，8 个演示按钮全部指向 `https://eldercare.0520888.xyz/...` 绝对真实地址；README、`REPORT.md`、`demo-script.md`、`demo-public/index.html` 中旧只读快照链接已全部替换，双仓 HEAD 一致 | §15、§16、`docs/site-links-evidence.txt` |
| 证据同批 | 以 `6868ce3` 为源码基线，在 `2026-12-30T07:50:46Z ~ 07:55:25Z` 单一时间窗内重置演示租户并连续执行 MVP 闭环、官网截图、链接可达、真操作、双语 26 态五套验收，全部同批 PASS | `docs/mvp-loop-evidence.txt`（批次 `BATCH-202612300750`）及以下同批证据 |
| 修 CI 红叉 | **已转绿**：GitHub Actions run `52706376805`（`6868ce3`）`backend` / `frontend` 双 job `success`。此前失败根因三项：① `schema.sql` 含 `CREATE DATABASE` 而 CI 用受限用户导入 MySQL 8.0 报权限错 → 改 `root` 导入；② runner 默认 UTC 使 `LocalDateTime.now()` 早于北京时间 seed 记录 → 后端统一 `Asia/Shanghai` 并设置 CI `TZ`/`user.timezone`；③ 测试硬编码 138/86 与任务初始状态、运行时数据耦合 → 动态读取数据源并在事务内重置任务状态 | GitHub Actions `52706376805`；`backend` 19/19 测试通过 |
| 健康检查粘连 | `SystemController` 将 `mysql: "UP:26.10.0"` / `redis: "UP:PONG"` 拆分为 `mysql: UP`、`mysqlVersion: 26.10.0`、`redis: UP`、`redisPong: PONG` 与 `components` 结构化对象；`/api/system/health` 普通态不再暴露 `auth`/`tenantInterceptor` 技术字段（仅 `?debug=1` 输出）；前端 debug 展示同步分离 | `docs/mvp-loop-evidence.txt` §1、`ProductionSecurityTest#healthAndCorsWhitelistWork` |
| 截图可放大 | 官网 8 组双语实拍新增点击放大层（支持按钮/Esc/遮罩关闭，语言切换同步中英图源与单语关闭按钮）；中英双态放大、单语与关闭均 PASS | `docs/site-evidence.txt` §5、`docs/screenshots/site/16-lightbox-en.png`、`17-lightbox-zh.png` |
| 状态中文 | H5 订单/任务/状态筛选、语音播报、IoT 通知正文均本地化；中文态普通文案零拉丁字母、英文态零汉字，技术专有名词保留原文、技术字段仅 debug 门控；验收批次 `26/26` 页面状态、0 违规（含 8 个验收写入的动态中文备注） | `docs/i18n-evidence.txt`、`docs/screenshots/i18n/` |

### 17.2 ChatGPT 真实 MVP 闭环逐条对照

| 验收项 | 公网实测结果 | 证据 |
| --- | --- | --- |
| 登录权限 | 未登录写 `401`；`demo` 登录 `STAFF` 200、`/api/auth/me` 200、Refresh 令牌轮换 200；`viewer` 登录 `VIEWER` 200 | `docs/mvp-loop-evidence.txt` §2 |
| 越权 403 | `VIEWER` 写订单 `403`（只读角色不能执行写操作）；伪造 `X-Tenant-Id: T-OTHER` `403`（与已认证租户不一致） | `docs/mvp-loop-evidence.txt` §2 |
| 预约写库 + Redis 防重 409 | `POST /api/appointments` 写库 200；同 `requestKey` 二次提交 `409`；Redis 锁键 `EXISTS=1`；预约列表回读新增记录；验收后 `DELETE` 释放锁 | `docs/mvp-loop-evidence.txt` §3 |
| 接单与服务记录写库 | `POST /api/orders` 创建 200、`POST /api/orders/{id}/status` 接单 `ACCEPTED` 200 并回读；`POST /api/care-tasks/{id}/accept` 200、`/record` 提交血压 158/98 写 `care_task` + `health_record` 200，任务回读 `COMPLETED` | `docs/mvp-loop-evidence.txt` §4、§5 |
| 语音查同一数据 | 护理记录 158/98 落库后，同一老人最新血压回读与语音播报均为「158 比 98」；IoT 上报 163/101 后语音同步变为「163 比 101」，家属告警含 163/101、设备 `online=true` | `docs/mvp-loop-evidence.txt` §5、§6 |
| 跨端状态变化 | 同批无头 Chrome 打开 H5 健康档案显示 `163 / 101`、H5 订单状态「已完成」、机器人点击「查询并播报」播报「163 比 101」、IoT 面板显示最新上报 163/101，四端一致；另 `docs/public-live-evidence.txt` 验证 H5 预约、机器人语音、IoT 上报三项浏览器真操作与 200 XHR/Fetch | `docs/screenshots/mvp/01~04-mvp-*.png`、`docs/public-live-evidence.txt` |
| 异常 409 / 403 证据 | 本批含 401 / 403 / 409 实测；连续写 429、恶意 Origin 无 ACAO、APK SHA256 一致见 `docs/deploy-curl-evidence.txt` | `docs/mvp-loop-evidence.txt` §2/§3/§8、`docs/deploy-curl-evidence.txt` |

### 17.3 本轮真实修复的缺陷

1. **`CareTaskService.submitRecord` 事务回滚异常（500）**：关联订单已 `COMPLETED` 时，原实现捕获 `BusinessException` 后 Spring 事务已被标记 rollback-only，提交时抛 `UnexpectedRollbackException`。改为先读订单状态再按合法序列流转，并新增回归测试 `careTaskRecordWithCompletedOrderDoesNotThrowRollbackException`。
2. **CI 时区与导入权限**：后端业务时间统一 `Asia/Shanghai`（`ApiResponse`、`IotService`、`CareTaskService`、`HealthService`），CI root 导入 schema 并设 `TZ`/`user.timezone`。
3. **验收脚本可重复性与单语纯净**：`verify-public-live.mjs` 不再依赖历史订单；`verify-mvp-loop.mjs` 以任务归属 `elderUserId` 做同源校验、验收备注改纯中文，避免污染中文单语。

### 17.4 同批证据索引（源码基线 `6868ce3dd3dc32f3c72b806c497abf7fb21e50b0`）

| 证据文件 | 采集时间（UTC） | 结果 |
| --- | --- | --- |
| `docs/mvp-loop-evidence.txt` | `07:50:46Z` | PASS（API 闭环 + 401/403/409 + 跨端浏览器一致性） |
| `docs/site-evidence.txt` | `07:52:23Z` | PASS（官网中英/桌面移动端/逐区块/点击放大/语言同步） |
| `docs/site-links-evidence.txt` | `07:53:44Z` | PASS（18 按钮地址合规、6 唯一公网入口 200） |
| `docs/public-live-evidence.txt` | `07:54:30Z` | PASS（H5 下单 / 语音 / IoT 真操作与 200 XHR） |
| `docs/i18n-evidence.txt` | `07:55:25Z` | PASS（26 态、0 违规、debug 门控） |
| 截图 | `docs/screenshots/mvp/01~04-mvp-*.png`、`docs/screenshots/site/`、`docs/screenshots/i18n/` | 同批采集 |

复现命令：`bash deploy/reset-demo-data.sh` 后依次运行 `deploy/verify-mvp-loop.mjs`、`deploy/verify-site.mjs`、`deploy/verify-site-links.mjs`、`deploy/verify-public-live.mjs`、`deploy/verify-i18n.mjs`（Node 22）。

---

## 18. 技术专有名词保留原文与全页截图同步（补充十一）

**规则调整**：此前为满足「中文态零拉丁字母」的硬校验，官网岗位要求把技术名逐字意译成中文，造成失真。现明确为「仅译普通文案」：中文态普通文案不夹带拉丁字母，英文态不含汉字；`Java`、`Spring Boot`、`MyBatis`、`MySQL`、`Redis`、`Android`、`uni-app`、`API`、`IoT`、`JPA`、`Hibernate`、`MQTT`、`APK`、`MB`、`TTL`、`SETNX`、`XML SQL`、`BaseMapper` 等技术专有名词在两种语言中均保留原文，技术字段与调试信息仍仅 `?debug=1` 显示。

### 18.1 逐页修正清单

| 页面 / 位置 | 修正前（生硬意译） | 修正后（保留原文） |
| --- | --- | --- |
| 官网 `#requirements` 第 1 条 | 十七版爪哇语言、三点五版启动框架、持久层映射框架，配合八版关系数据库与缓存；业务后端不使用对象关系映射框架 | Java 17、Spring Boot 3.5、MyBatis，配合 MySQL 8 与 Redis；业务后端不使用 JPA/Hibernate |
| 官网 `#requirements` 第 1 条实现 | 手写复杂结构化查询与基础映射并存；集成测试真连数据库与缓存 | 手写复杂 XML SQL 与 BaseMapper 并存；集成测试真连 MySQL 与 Redis |
| 官网 `#requirements` 第 2 条 | 关系数据库与缓存 / 缓存键带过期时间，预约锁加唯一索引兜底 | MySQL 与 Redis / 缓存键带 TTL，SETNX 预约锁加唯一索引兜底 |
| 官网 `#requirements` 第 3 条 | 一套跨端框架覆盖微信小程序、支付宝小程序与网页端 | uni-app 一套代码覆盖微信小程序、支付宝小程序与网页端 |
| 官网 `#requirements` 第 4 条及实现 | 原生安卓助老机器人，真编译出安装包 / 安装包装载页提供安装包直链 | 原生 Android 助老机器人，真编译出 APK / 安装页提供 APK 直链 |
| 官网 `#requirements` 第 5 条实现 | 业务接口与管理后台共用档案表 | 业务 API 与管理后台共用档案表 |
| 官网 `#requirements` 第 11 条实现 | 最小无线消息代理加操作台告警闭环 | MQTT 消息代理加操作台告警闭环 |
| 官网 `#highlights` 03、`#demo` 下载卡片与 API 卡片 | 绝不中英混排 / 安卓助老机器人安装包直链 / 数据接口、接口文档 | 普通文案不混排，技术专有名词保留原文 / Android 助老机器人 APK 直链 / 数据 API、API 文档 |
| `/download/` 元数据与 SVG 步骤图 | 5.62 兆字节 / 安卓 8.0 及以上 | 5.62 MB / Android 8.0 及以上（含中英词典与 SVG 文本同步） |
| `/download/` 演示入口链接 | 「家属端网页」`href="/"`（指向官网首页） | `href="/app/"`（指向真实业务应用） |

其余页面（H5 7 页、机器人首页/健康/语音、IoT 面板）中文态普通文案本就不含生硬意译，经逐页复检无需改动；`/admin/` 为第三方 Erupt 技术后台、Android APK 内置原生界面不做应用内双语的边界保持不变。

### 18.2 验收规则升级与截图同步

- `deploy/verify-i18n.mjs` 与 `deploy/verify-site.mjs` 同步升级：新增 `PROPER_NOUNS` 白名单（仅放行精确技术名）与 `TRANSLATED_TECH` 意译黑名单；中文态对白名单以外的拉丁字母仍判违规，英文态仍零汉字；`TECH` 调试字段黑名单移除 `MQTT/Redis/MySQL` 并补充 `IOT:MQTT`、`IOT:HTTP` 原始来源字段，确保 debug 门控不回退。
- 重跑 `bash deploy/sync-www.sh` 同步最新 16 张双语实拍至官网画廊，随后重新采集全部截图与证据：

| 验收 | 时间（UTC） | 结果 | 证据 |
| --- | --- | --- | --- |
| `deploy/verify-i18n.mjs` | `08:19:07Z` | PASS（26 态、0 违规、debug 门控通过） | `docs/i18n-evidence.txt`、`docs/screenshots/i18n/`（27 张） |
| `deploy/verify-site.mjs` | `08:21:39Z` | PASS（官网中英/桌面移动端/逐区块/放大/语言同步全部通过，违规 NONE） | `docs/site-evidence.txt`、`docs/screenshots/site/`（17 张，含 `05-requirements-zh.png`、`11-requirements-en.png`） |
| `deploy/verify-site-links.mjs` | `08:21:21Z` | PASS（18 个按钮地址合规、6 个唯一公网入口 200） | `docs/site-links-evidence.txt` |

---

## 19. 版本号、数字与规格单位保留原样（补充十二）

**规则**：版本号不译中文数字（「三点五版」这类表述消除），全站版本号、计数数字与规格单位保留阿拉伯数字与原单位；中文/英文仅翻译普通文案。此前 §18 已落实的 `Java 17`、`Spring Boot 3.5`、`MySQL 8`、`Android 8.0`、`1.0.0`、`5.62 MB`、`6 小时` 口径在本轮扩展到全站其余中文数字表达。

### 19.1 逐页修正清单

| 页面 / 位置 | 修正前 | 修正后（中 / 英对齐） |
| --- | --- | --- |
| 官网首屏统计第 4 项 | `六` + `小时演示数据定时重置` | `6` + `小时演示数据定时重置` / `6` + `hours demo data reset cycle` |
| 官网 `#highlights` 03 | 普通文案不混排，技术专有名词保留原文 | 普通文案不混排，**版本号、数字与单位保留原样**，技术字段仅在调试态显示 / `version numbers, figures and units stay as-is` |
| 官网 `#features` 机器人卡片 | 大字三入口与亲情通话防误触确认 | 大字 **3** 入口与亲情通话防误触确认 / `Large-text 3-entry home...` |
| 官网 `#gallery` 机器人卡片 | 助老机器人首页 · 大字三入口与防误触 | 助老机器人首页 · 大字 **3** 入口与防误触 / `Robot Home · 3 Large-Text Entries & Guard` |
| 官网 `#requirements` 第 3 条 | uni-app 一套代码 / 三端构建全部通过 | uni-app **1** 套代码 / **3** 端构建全部通过 / `1 uni-app codebase` / `All 3 builds pass` |
| 官网 `#requirements` 第 5 条 | 老人、家属、护理员三类角色档案 | 老人、家属、护理员 **3** 类角色档案 / `CRUD for 3 roles: Senior, Family and Caregiver` |
| 官网 `#requirements` 第 6 条 | 四态状态机 | **4** 态状态机 / `4-state machine` |
| 官网 `#requirements` 第 8 条实现 | 同请求标识二次提交 | 同请求标识 **2** 次提交 / `a 2nd submission with the same request key` |
| 官网 `#demo` 演示说明 | 演示数据每六小时自动重置 | 演示数据每 **6** 小时自动重置 / `every 6 hours` |
| `/download/` 安装步骤标题 | 四步完成安装 | **4** 步完成安装 / `4 Steps to Install` |

已核对全站其余版本号与规格数字均为原样：`Java 17`、`Spring Boot 3.5`、`MySQL 8`、`Android 8.0`、`1.0.0`、`5.62 MB`、`6 小时`、`11 条`、`6 个`、`3 端`，计时器 `每 10/30/60 秒`。固定中文词组（「一键」「二选一」「二次确认」「第三方」「每一位」「同一份」）属普通文案，不作机械替换。

**边界说明**：临床计量单位中文态仍按补充六本地化为「毫米汞柱 / 次/分 / 毫摩尔/升」（英文态 `mmHg / bpm / mmol/L`），以避免适老中文界面出现拉丁字母；规格单位（MB）与版本号（3.5 / 8.0）则一律保留原样。

### 19.2 规则升级与重采证据

`deploy/verify-i18n.mjs` 与 `deploy/verify-site.mjs` 的 `TRANSLATED_TECH` 增加中文数字规格黑名单（`三点五`、`十七版`、`八版`、`六小时`、`四步`、`三端构建`、`三类角色`、`四态`、`三入口`、`一套代码`、`二次提交`），防止后续回退；debug 门控与技术名白名单保持不变。

| 验收 | 时间（UTC） | 结果 | 证据 |
| --- | --- | --- | --- |
| `deploy/verify-i18n.mjs` | `08:26:38Z` | PASS（26 态、0 违规、debug 门控通过） | `docs/i18n-evidence.txt`、`docs/screenshots/i18n/`（27 张） |
| `deploy/verify-site.mjs` | `08:28:10Z` | PASS（官网中英/桌面移动端/逐区块/放大/语言同步全部通过，违规 NONE） | `docs/site-evidence.txt`、`docs/screenshots/site/`（17 张） |
| `deploy/verify-site-links.mjs` | `08:29:08Z` | PASS（18 个按钮地址合规、6 个唯一公网入口 200） | `docs/site-links-evidence.txt` |

---

## 20. Android APK 紧急重做与公网后端改造（补充十三，待界面确认）

**结论**：Android 工程已按 Material3 / Jetpack Compose 重做并改为公网相对 `api/` 路径，本地 `assembleDebug` 编译通过、公网接口全部可达；**下载页 APK 未替换，等待小乐确认界面预览**。

### 20.1 问题与修复

| 项 | 旧版 | 新版 |
| --- | --- | --- |
| 后端地址 | `http://10.0.2.2:8081/api`（仅模拟器宿主机，真机不可达） | `https://eldercare.0520888.xyz/` + 相对 `api/...` 路径 |
| 鉴权 | 无令牌，业务接口 401 | `POST api/auth/demo-login` 自动获取 Bearer 令牌；401 静默重登重试 |
| 错误提示 | 直接显示异常文本（含地址/端口/技术栈） | 老人可读中文文案：「暂时连不上服务，请检查手机网络后稍后再试。」等；零 IP/端口/状态码/堆栈 |
| 数据来源 | `IOT:MQTT:BP-DEMO-001` 原文 | 「血压计」 |
| 界面 | XML 布局 + 3 个 AppCompatActivity | 单 `ComponentActivity` + Navigation Compose + Material3，大字适老默认开启，亲情通话二次确认 |
| 视觉 | 旧色值 `#1E6F67` / `#F4F7F6` | 与官网 `site.css` 一致：`#0F766E` / `#14B8A6` / `#0B5A54` / `#F4F7F6` / `#E7F5F2` / `#DCE7E4` / `#B45309`，16dp 卡片圆角、12dp 按钮圆角、16dp 图标胶囊 |
| 离线缓存 | SharedPreferences | Room，明确标注「不是最新结果」 |

实际使用栈见 `android-robot/README.md`：Kotlin / Compose + Material3 / Navigation Compose / MVVM + StateFlow / Coroutines + Flow / Hilt / Retrofit + OkHttp + Gson / Room / DataStore Preferences / `SpeechRecognizer` + `TextToSpeech`；未使用 Coil，无 XML 布局与 Fragment（`ComposeView` 桥接说明已写入 README）。

### 20.2 验收与证据

| 项目 | 时间（UTC） | 结果 | 证据 |
| --- | --- | --- | --- |
| `./gradlew :app:assembleDebug` | `08:43:09Z` | BUILD SUCCESSFUL（40 tasks，0 警告）；18,407,610 bytes，SHA-256 `d1e22f580cb9de1d3c5fdc61d20af009b25139ff2e153fc3c5fe228dee269f0e`，versionCode 2 / 2.0.0 | `docs/android-build-evidence.txt` |
| `deploy/verify-android-api.mjs` | `08:36:41Z` | PASS（demo-login / system/health / latest-blood-pressure / health/records / voice/query 全部 200，无令牌 401，零本机地址与技术栈泄漏） | `docs/android-public-api-evidence.txt` |
| 新界面预览 | `08:44Z` | 首页 / 防误触弹窗 / 健康记录 / 语音助手 4 张 412×915 预览图（按 Compose 令牌 1:1 渲染，数据取自公网真实接口） | `docs/android-preview/preview.html`、`docs/screenshots/android-preview/` |

**发布边界**：下载页 `/download/` 与 APK 直链保持旧版不变；确认预览后需同步替换 APK、更新下载页大小/SHA-256 与相关文档，并重跑 `verify-site.mjs` / `verify-i18n.mjs` / `verify-site-links.mjs`。
