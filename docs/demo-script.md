# 5 分钟面试演示脚本（智慧养老 SaaS JD 定制原型）

> 用途：面试官要求「现场演示原型」时，按本脚本 5 分钟走完技术栈、业务闭环与诚实边界。
> 数据与截图全部虚构/真跑采集；公开演示链接为**只读静态快照**，完整可写链路请在本地启动后端后演示。

## 演示前准备（30 秒）

| 项 | 本地完整演示 | 公开只读演示 |
| --- | --- | --- |
| 入口 | `http://127.0.0.1:5174/`（H5）、`http://127.0.0.1:8082/`（机器人模拟器）、`http://127.0.0.1:8083/`（Erupt 后台） | 见 README 顶部「公开演示链接」 |
| 基础设施 | MySQL `:3307` + Redis `:6380`（或 `docker-compose up -d`） | 不需要，快照已内置 |
| 后端 | `java -jar backend/target/eldercare-backend-1.0.0.jar`（`MYSQL_PORT=3307 REDIS_PORT=6380`） | 不连接后端，写操作禁用 |
| 健康检查 | `curl http://127.0.0.1:8081/api/system/ping` → `mysql: UP:26.10.0`、`redis: UP:PONG` | 页面顶部显示相同快照状态 |

---

## 时间轴（总计 5 分钟）

### 00:00–00:30｜开场定位（先讲清楚「为 JD 定制」）
- 话术：「这是一个**严格按智慧养老 SaaS 岗位 JD 逐条定制**的面试展示原型，不是通用后台模板。JD 11 条要求逐条对应 README 第 2 节的实现位置与演示方式；业务后端是 Java 17 + Spring Boot 3.5 + MyBatis + MySQL 8 + Redis，**零 JPA/Hibernate**；前端 uni-app 一套代码覆盖微信小程序、支付宝小程序、H5；机器人端是 Android 原生 Kotlin 工程配 Web 语音模拟器。」
- 展示：README 第 1 节 5 张真跑截图 + 第 2 节 11 条对照表。

### 00:30–01:15｜栈对齐与 Erupt 边界（回答「是不是堆框架」）
- 打开 `backend/pom.xml`：指出 `<java.version>17</java.version>`、`spring-boot-starter-parent:3.5.0`、`mybatis-spring-boot-starter:3.0.5`，无 `spring-boot-starter-data-jpa` / `hibernate-core`。
- 打开 `backend/src/main/resources/mapper/HealthRecordMapper.xml`：手写 SQL，说明没有 MyBatis-Plus 生成代码和 JPA 注解。
- 打开 `admin-erupt/pom.xml` 与 `README.md` §3「Erupt 2.5.0 与 JD 栈的关系」：
  - 坐标**先核实再使用**：`xyz.erupt:erupt-spring-boot-starter:2.5.0`（Maven Central 存在；`xyz.erupt:erupt-starter:2.5.0` 不存在）。
  - Erupt 的 UPMS 传递引入 JPA，因此**独立进程 8083** 承担管理后台 CRUD/RBAC，不污染 JD 业务栈；与 `backend/` 共享 `sys_user` 表，5 张业务表结构零改动。

### 01:15–02:00｜三角色 CRUD 与订单状态机
- `curl -s 'http://127.0.0.1:8081/api/users?role=CAREGIVER'` → 返回虚构护理员列表。
- 展示 `service/OrderService.java` 的四态状态机：`PENDING → ACCEPTED → IN_SERVICE → COMPLETED`。
- 现场演示非法跃迁被拒（只读命令，不会修改数据；订单列表见 `docs/curl-evidence.txt` §3）：
  ```bash
  curl -s -w '\nHTTP %{http_code}\n' -X POST http://127.0.0.1:8081/api/orders/2/status \
    -H 'Content-Type: application/json' -d '{"status":"COMPLETED"}'
  ```
  实测响应：`{"code":409,"message":"非法状态流转: PENDING -> COMPLETED"}` + HTTP 409。
- 补充：H5 家属端订单详情有推进按钮；护理员端接单与订单联动。

### 02:00–02:45｜Redis 两处实处（不是装饰性接入）
- **最新值缓存**：`service/HealthService.java`，key `eldercare:health:latest:BLOOD_PRESSURE:1`，TTL 1800s；上报时按测量时间刷新缓存，读取优先缓存、未命中查 MySQL 回填，Redis 异常降级直查 MySQL。
  ```bash
  redis-cli -p 6380 get 'eldercare:health:latest:BLOOD_PRESSURE:1'
  ```
- **预约防重复提交**：`service/AppointmentService.java`，`SETNX + TTL 600s` + DB `request_key` 唯一索引兜底；同 `requestKey` 第二次提交返回 HTTP 409（证据 `docs/curl-evidence.txt` §9）。

### 02:45–03:30｜健康到语音闭环（核心亮点）
- 展示链路：`护理任务提交服务记录 / 健康上报 → health_record + Redis 缓存 → GET /api/health/elder/1/latest-blood-pressure → POST /api/voice/query → 播报文本 → TTS 朗读`。
- 现场执行：
  ```bash
  curl -s http://127.0.0.1:8081/api/health/elder/1/latest-blood-pressure
  curl -s -X POST http://127.0.0.1:8081/api/voice/query \
    -H 'Content-Type: application/json' \
    -d '{"text":"帮我查一下上次量的血压","elderUserId":1,"mode":"auto"}'
  ```
  预期：最近血压 `138/86 mmHg（2026-12-30 08:30）`；播报「最近一次血压为 138 比 86 毫米汞柱，测量时间 2026年12月30日 08:30。」
- 打开机器人模拟器（`http://127.0.0.1:8082/`）→ 点「语音助手」→ 文本兜底或语音输入 → 点击播报，对应截图 `docs/screenshots/04-voice-bp-result.png`。
- 说明可选 `mode=deepseek`（仅读本地环境变量 `DEEPSEEK_API_KEY` 做 7 类意图枚举分类，**不生成数值、不诊断**），`mode=rule` 走默认规则引擎；环境变量未配置或远端失败自动降级。

### 03:30–04:20｜适老数值与防误触
- H5 顶栏点「大字适老模式」：字号 **16px → 22px**、提高对比度、加大按钮，状态持久化（`api/elder-mode.ts`、`App.vue`）。
- 机器人大字首页三入口（亲情通话 / 健康记录 / 语音助手）：
  - 亲情通话点击弹出二次确认，长按 2 秒同样触发确认，触摸抬起取消计时（`android-robot/.../MainActivity.kt`、`robot-simulator/app.js`）。
  - 明确说明：**亲情通话是入口占位，未接 RTC**，真实通话需另接声网 / 腾讯云 TRTC / WebRTC。

### 04:20–05:00｜诚实边界收尾（主动讲，别等追问）
- 逐条念 README §8 核心边界：
  1. 语音默认规则关键词匹配，**不是大模型**；DeepSeek 可选模式也仅做意图枚举分类，数值始终来自 MySQL。
  2. 亲情通话占位、未接 RTC。
  3. 多租户与角色隔离为架构预留，业务侧未实现完整多租户数据隔离与登录鉴权（Erupt UPMS 权限仅属管理后台）。
  4. 健康数据合规：《个人信息保护法》《数据安全法》、单独同意、加密、审计、脱敏；当前全为虚构演示数据。
  5. 本机缺 Android SDK 35，Kotlin 工程未编译 APK（源码、Manifest、布局、Gradle Wrapper 完整，`./gradlew --version` 可运行）。
  6. 微信/支付宝小程序三端构建通过但未真机运行；H5 为完整可运行端。
  7. docker-compose 按 JD 用 `mysql:8.0`；本机 Docker daemon 未运行，真跑采用本机 MySQL 26.10.0 / Redis 8.12.0（3307/6380 隔离）。
  8. 公开演示链接因沙箱不支持 Java/MySQL/Redis，为只读静态快照，不接受写操作。

---

## 面试官常见追问与应答要点

| 追问 | 应答 |
| --- | --- |
| 为什么业务后端不用 JPA？ | JD 明确要求「不要 JPA/Hibernate」，因此 Mapper XML 手写 SQL；Erupt 自带 JPA 所以拆到独立进程，保证业务侧零 JPA。 |
| Erupt 2.5.0 是怎么确认能用的？ | 先查 Maven Central 坐标（starter 真名 `erupt-spring-boot-starter:2.5.0`），再 `mvn package` 与真跑验证登录/菜单/CRUD，确认与后端共享 `sys_user` 且业务表结构零改动。 |
| Redis 和 MySQL 数据不一致怎么办？ | 最新值缓存按 `measuredAt` 比较，仅新测量不早于缓存才刷新；缓存 TTL 1800s，Redis 异常降级直查 MySQL；预约锁 TTL 600s 且有 DB 唯一索引兜底，锁过期后仍由唯一索引防重。 |
| 语音用了大模型吗？ | 默认是规则关键词原型，不包装为大模型。可选 DeepSeek 仅做 7 类意图枚举分类，数值与播报文本由本地 MySQL 记录拼装，密钥只读本地环境变量、不入库不入仓。 |
| 亲情通话能打吗？ | 不能，是防误触入口占位，生产需另接 RTC；已在 README 与页面明确标注。 |
| 多租户/权限为什么没做全？ | 作为架构预留，当前演示聚焦 JD 功能与栈对齐；Erupt UPMS 权限属于管理后台，业务 API 未做完整租户隔离与鉴权，属于明确的诚实边界。 |
| 健康数据如何合规？ | 真实上线需单独同意、传输与存储加密、审计日志、脱敏与最小必要采集；本项目演示数据全部虚构，未接入任何真实个人健康信息。 |
| Android 为什么没 APK？ | 本机无 Android SDK 35，`./gradlew :app:compileDebugKotlin` 报 `SDK location not found`；源码结构完整，装 SDK 后即可编译。 |

---

## 现场故障兜底

1. **后端连不上**：先 `curl http://127.0.0.1:8081/api/system/ping`；若 MySQL/Redis 未起，启动 `docker-compose up -d` 或本机 3307/6380 实例；前端无后端时会显示明确错误提示，不会用假数据冒充。
2. **麦克风不可用 / 浏览器不支持 Web Speech API**：模拟器提供文本输入兜底，直接输入「帮我查一下上次量的血压」。
3. **公开演示链接误以为可写**：说明只读快照是为防写滥用，写操作演示切本地 H5 与后端。
4. **DeepSeek 不可用**：`mode=rule` 或默认 `mode=auto` 自动降级规则引擎，链路不受影响。

## 证据索引

- 真跑截图：`docs/screenshots/01-family-h5.png` ~ `05-erupt-admin.png`
- 真联调响应：`docs/curl-evidence.txt`（12 组，含重复预约 HTTP 409、Redis 缓存、Erupt CRUD 一致性、DeepSeek 可选模式）
- 测试：`cd backend && mvn test` → 8/8 全绿（真 MySQL + 真 Redis）
- 构建：`npm run build:h5` / `build:mp-weixin` / `build:mp-alipay` 全部通过
- 详细对照与边界：`README.md` §2、§3、§7、§8；`REPORT.md`
