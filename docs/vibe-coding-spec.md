# P0 Vibe Coding 规范与 AI 代码审查清单

> 来源：Gemini 设计稿 `docs/gemini-design-20261230.md` 的「JD截图对照补充」P0 要求；由 WorkBuddy 落地并对照实现。

## 1. Vibe Coding 协作规范（AI 辅助研发）

| 环节 | 规范 | 本原型落点 |
| --- | --- | --- |
| 需求输入 | 逐条列出 JD / 补充要求，明确「必须实现」与「诚实边界」，禁止把占位写成已实现 | `README.md` §2 逐条对照表、§8 诚实边界 |
| 技术选型 | 先核实坐标与兼容性再引入，不硬凑版本 | `xyz.erupt:erupt-spring-boot-starter:2.5.0`、`erupt-ai:2.5.0`、`mybatis-plus-spring-boot3-starter:3.5.19`、`spring-ai-bom:1.1.2` 均经 Maven Central + 真跑验证 |
| 代码生成 | 后端零 JPA/Hibernate；每个生成文件必须能编译、能跑测试；Mapper 继承 `BaseMapper` 且保留复杂 XML SQL | `backend/pom.xml`、`backend/src/main/resources/mapper/*.xml`、`ElderCareIntegrationTest` 11/11 |
| 密钥与隐私 | 密钥仅读进程环境变量，禁止入库、入仓、入聊天、入截图；全部为演示数据 | `DEEPSEEK_API_KEY`（`System.getenv` + `@Conditional`）、隐私扫描 0 命中 |
| 验证闭环 | 每轮改动都跑真 MySQL/Redis 集成测试 + 真 curl/无头浏览器截图，失败如实记录 | `mvn test`、`docs/curl-evidence.txt`、`docs/iot-evidence.txt`、`docs/iot-panel-evidence.txt`、`docs/screenshots/` |
| 交付同步 | README / REPORT / 演示脚本 / 双仓 HEAD 同步，攒批 commit 后核对远端一致 | GitHub `kekee0724` / Gitee `kekeeTop` |

## 2. AI 代码审查清单（人工复核项）

- [ ] **技术栈对齐**：`mvn dependency:tree` 确认 `backend` 有 `mybatis-plus-spring-boot3-starter`、`spring-ai-starter-model-openai`，无 `spring-boot-starter-data-jpa` / `hibernate-core`；Erupt 与 erupt-ai 只在独立 `admin-erupt/`。
- [ ] **SQL 安全与隔离**：Mapper XML 使用 `#{}` 参数绑定；MyBatis-Plus `TenantLineInnerInterceptor` 自动带 `tenant_id`，`TenantFilter` 对 `X-Tenant-Id` 做白名单校验 `[A-Za-z0-9_-]{1,32}`。
- [ ] **状态机与幂等**：订单四态禁止非法跃迁（409）；预约 `SETNX + TTL 600s` + DB 唯一索引；IoT 心跳 Redis TTL 90s；健康最新值缓存按 `measuredAt` 刷新。
- [ ] **数值来源真实性**：语音播报与 erupt-ai `QUERY_LATEST_BP` 的数值一律来自 MySQL/MyBatis-Plus 记录，LLM 只做意图枚举分类，不生成健康数值或诊断结论。
- [ ] **离线降级**：无 `DEEPSEEK_API_KEY` 时 Spring AI Bean 不创建，`/api/voice/query` 降级规则引擎；Android 断网时用 SharedPreferences 缓存展示/播报并标注「离线缓存」，不造假数据。
- [ ] **适老与防误触**：大字适老字号 16px→22px、按钮热区 ≥56dp、亲情通话点击二次确认 + 长按 2s。
- [ ] **合规与边界**：健康数据属敏感个人信息，README 主动提《个人信息保护法》《数据安全法》；IoT 告警仅站内通知记录、最小 MQTT Broker 非生产；不夸大语音/通话/IoT 能力。
- [ ] **可复现证据**：`mvn test` 全绿、三端 `npm run build:*` 通过、截图由无头浏览器真跑采集、证据文件可追溯。

## 3. 与 Gemini 设计稿的差异说明（诚实标注）

Gemini 设计稿给出更完整的目标架构（Nginx 网关 JWT、`org_tenant`/`family_elder_rel` 等 13 张表、语音状态机 IDLE/RECORDING/ASR/ROUTING/TTS/SPEAKING、ASR>4s 降级、RTC 异常纯语音）。本原型按 JD 优先落地可运行闭环，差异如下：

- 网关 JWT 与服务拆分：未引入 Nginx/JWT 网关，采用模块化单体 + 单租户 `tenant_id` 行级过滤演示。
- 语音状态机：Android/Web 实现录音→识别→意图→播报主链路与文本兜底，未实现 500ms 防抖与 `deviceCode+reqSeq` 5s 幂等（列为后续生产项）。
- 亲情通话：仅防误触入口占位，未接 RTC（设计稿中的 RTC 异常降级尚不适用）。
