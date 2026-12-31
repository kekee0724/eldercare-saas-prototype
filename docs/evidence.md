# 验收证据索引

原 README 首屏的验收与口径说明下沉至此，正文只保留入口链接。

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


## 证据文件

- 公网真操作：`docs/public-live-evidence.txt`
- 官网截图：`docs/site-evidence.txt`、`docs/screenshots/site/`
- 演示链接：`docs/site-links-evidence.txt`
- MVP 闭环：`docs/mvp-loop-evidence.txt`
- 其余 `docs/*evidence*.txt` 按文件名检索。
