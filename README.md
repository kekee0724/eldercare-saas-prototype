# 智慧养老 SaaS JD 原型（eldercare-saas-prototype）

面向面试展示的智慧养老 JD 技术栈原型：Java 17 + Spring Boot 3.5 + MyBatis + MySQL 8 + Redis 后端，uni-app（Vue3 + Vite）一套代码覆盖微信小程序 / 支付宝小程序 / H5，Android 原生 Kotlin 助老机器人工程 + Web 机器人模拟器语音查血压。

> **演示数据全部虚构**（如「演示老人甲」「演示小区 1 号楼 101」、血压 138/86 mmHg），不含任何真实个人信息、真实联系方式或凭证。语音意图为规则关键词解析原型，不是大模型；亲情通话仅为入口占位。

## 1. 技术栈与 JD 一一对应

| JD 要求 | 本项目选型与版本 | 位置 |
| --- | --- | --- |
| Java 17 | OpenJDK 17.0.14（`<java.version>17</java.version>`） | `backend/pom.xml` |
| Spring Boot 3.5.x | `spring-boot-starter-parent:3.5.0` | `backend/pom.xml` |
| MyBatis（**不要 JPA/Hibernate**） | `mybatis-spring-boot-starter:3.0.5`（MyBatis 3.5.x），Mapper XML 手写 SQL，pom 中无 JPA/Hibernate 依赖 | `backend/src/main/resources/mapper/*.xml`、`backend/src/main/java/com/eldercare/mapper/` |
| MySQL 8 | `mysql:8.0`（docker-compose）+ `mysql-connector-j`（Boot BOM 管理），utf8mb4，5 张业务表 | `docker-compose.yml`、`backend/src/main/resources/db/{schema,data}.sql` |
| Redis | `spring-boot-starter-data-redis` + `StringRedisTemplate`；docker-compose 用 `redis:7-alpine` | `backend/.../service/HealthService.java`、`AppointmentService.java` |
| uni-app 一套代码三端 | `@dcloudio/uni-app:3.0.0-alpha-5040220261229001`（Vue3 + Vite 5.2.8），`manifest.json` 配 `mp-weixin` / `mp-alipay` / `h5` | `frontend-uniapp/src/manifest.json`、`frontend-uniapp/package.json` |
| Android 原生 Kotlin 机器人 | Kotlin 2.0.21 + AGP 8.7.3 + compileSdk 35 + Java 17，`SpeechRecognizer` + `TextToSpeech` | `android-robot/` |
| Web 机器人模拟器 | 原生 HTML/CSS/JS + Web Speech API + `speechSynthesis`，静态页独立端口 | `robot-simulator/` |

### Redis 的两处明确用途
1. **健康数据最新值缓存**：`eldercare:health:latest:{BLOOD_PRESSURE|HEART_RATE|BLOOD_GLUCOSE}:{elderUserId}`，TTL 1800s。上报血压时主动刷新缓存（仅当新测量时间不早于缓存时间），`GET /api/health/elder/{id}/latest-blood-pressure` 优先读缓存，未命中查 MySQL 并回填；Redis 异常时降级直查 MySQL。
2. **预约防重复提交**：`POST /api/appointments` 要求 `requestKey`，用 `SETNX + TTL 600s`（`eldercare:appointment:lock:{requestKey}`）拦截重复提交返回 HTTP 409；数据库 `appointment.request_key` 唯一索引兜底；取消预约时释放锁。

## 2. JD 要求 → 实现位置 → 演示方式对照表

| JD 要求 | 实现位置 | 演示方式 |
| --- | --- | --- |
| 统一响应、参数校验、演示 seed 虚构数据 | `common/ApiResponse.java`、`GlobalExceptionHandler.java`、`dto/RequestDtos.java`（Jakarta Validation）；`db/schema.sql`、`db/data.sql` | `curl http://127.0.0.1:8081/api/users`；非法请求返回统一错误体 |
| docker-compose 起 MySQL8 + Redis | `docker-compose.yml`（含 schema/data 初始化挂载） | `docker compose up -d` |
| 老人/家属/护理员三角色 CRUD | `UserController.java`、`UserService.java`、`UserMapper.xml` | `GET/POST/PUT/DELETE /api/users`，`role=ELDER/FAMILY/CAREGIVER` |
| 订单创建/状态流转/查询 | `OrderController.java`、`OrderService.java`（PENDING→ACCEPTED→IN_SERVICE→COMPLETED 状态机校验） | `POST /api/orders`、`POST /api/orders/{id}/status`、`GET /api/orders`；H5 订单详情推进按钮 |
| 血压/心率/血糖上报与查询 | `HealthController.java`、`HealthService.java`、`HealthRecordMapper.xml` | `POST/GET /api/health/records`；H5 健康数据页快捷上报 |
| 最近一次血压查询接口（语音原型用） | `GET /api/health/elder/{elderId}/latest-blood-pressure` | `curl .../latest-blood-pressure` 返回 138/86 mmHg（2026-12-30 08:30） |
| 家属上门预约（时段、服务类型）+ Redis 防重复 | `AppointmentController.java`、`AppointmentService.java` | H5 家属端「服务预约」；同 `requestKey` 连续提交第二次返回 409（见 `docs/curl-evidence.txt` §9） |
| 护理员任务列表、接单、服务记录（文字+健康测量值） | `CareTaskController.java`、`CareTaskService.java` | H5 护理员端「护理任务」→ 确认接单 → 提交服务记录；测量值自动写入健康档案并刷新缓存 |
| AI 语音意图接口 `POST /api/voice/query` | `VoiceController.java`、`VoiceIntentService.java`（规则+关键词，诚实标注 `rule-keywords-prototype`） | 请求「帮我查一下上次量的血压」→ 返回 `intent=LATEST_BLOOD_PRESSURE`、`answer` 播报文本与记录 |
| 家属端：预约表单/订单列表详情/健康数据 | `frontend-uniapp/src/pages/family/*` | H5 构建运行，真实连本地后端 |
| 护理员端：任务列表/接单/服务记录表单 | `frontend-uniapp/src/pages/caregiver/*` | H5 构建运行 |
| 大字适老模式开关 | `api/elder-mode.ts`、`components/ElderToggle.vue`、`App.vue` CSS 变量 | 首页切换开关：字号 16→22px、高对比、按钮加大；持久化到 uni storage |
| 调真实后端 API、无后端明确报错不造假 | `api/request.ts`、`robot-simulator/app.js`、`android-robot/.../ApiClient.kt` | 停掉后端后页面显示明确错误提示，无假数据 |
| 机器人大字首页三入口 + 健康记录大字列表 | `android-robot/app/src/main/res/layout/*`、`.kt` | Android Studio 编译运行；无 SDK 时可用 Web 模拟器演示 |
| 防误触（二次确认大按钮、长按确认） | `MainActivity.kt`（点击弹窗 + 长按 2s）、`robot-simulator/app.js` | 首页「亲情通话」点击或长按 2 秒触发确认框 |
| 语音查血压（SpeechRecognizer + TTS） | `VoiceAssistantActivity.kt`、`robot-simulator/app.js` | 说「帮我查一下上次量的血压」→ 后端返回播报文本并 TTS 读出时间与结果；无麦克风用文本兜底 |
| 真实截图（后端+MySQL+Redis 真跑） | `docs/screenshots/01~04.png`，复现脚本 `docs/capture.mjs` | 见下方截图与 `REPORT.md` |

## 3. 架构图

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
  subgraph BE["Spring Boot 3.5.0 后端 (Java 17)"]
    CTRL["REST Controllers<br/>统一响应 + 参数校验"]
    SVC["Services<br/>用户/订单/健康/预约/护理任务/语音意图"]
    MP["MyBatis Mapper XML<br/>无 JPA/Hibernate"]
  end
  subgraph DATA["存储"]
    MY["MySQL 8<br/>5 业务表 + 演示 seed"]
    RD["Redis<br/>最新血压缓存 + 预约 SETNX 防重"]
  end
  H5 --> CTRL
  MPW --> CTRL
  MPA --> CTRL
  AND --> CTRL
  SIM --> CTRL
  CTRL --> SVC --> MP --> MY
  SVC --> RD
```

## 4. 启动步骤

### 4.1 基础设施（MySQL 8 + Redis）
```bash
docker compose up -d
# 等待健康：docker compose ps
```
`docker-compose.yml` 自动导入 `backend/src/main/resources/db/schema.sql` 与 `data.sql`。默认 MySQL `3306`、Redis `6379`，演示账号见 compose 文件（**仅本地演示用，非真实凭证**）。

如本机没有 Docker daemon，可直接用本机 MySQL 8+/Redis 并导入上述 SQL，通过环境变量覆盖端口。

### 4.2 后端（Java 17 + Maven）
```bash
cd backend
mvn test                       # 7 项真 MySQL + 真 Redis 集成测试（需先启动基础设施）
mvn package -DskipTests
java -jar target/eldercare-backend-1.0.0.jar
# 默认 http://127.0.0.1:8081/api；可用 MYSQL_PORT / REDIS_PORT / SERVER_PORT 覆盖
```
验证：`curl http://127.0.0.1:8081/api/system/ping` 应返回 `mysql: UP:...`、`redis: UP:PONG`。

### 4.3 uni-app 三端
```bash
cd frontend-uniapp
npm install
npm run dev:h5                # http://127.0.0.1:5173
npm run build:h5              # 产物 dist/build/h5
npm run build:mp-weixin       # 产物 dist/build/mp-weixin，微信开发者工具导入
npm run build:mp-alipay       # 产物 dist/build/mp-alipay，支付宝小程序开发者工具导入
```
H5 默认连接当前主机名 `http://<host>:8081/api`，可用 `VITE_API_BASE_URL` 覆盖。小程序真机调试请将 `manifest.json` 的 `mp-weixin.appid` 从 `touristappid` 占位改为自己的 AppID，并在开发者工具勾选「不校验合法域名」或配置合法域名。

### 4.4 机器人 Web 模拟器
```bash
cd robot-simulator
python3 -m http.server 8082 --bind 127.0.0.1
# 浏览器打开 http://127.0.0.1:8082/，可在右上角修改后端 API 地址
```

### 4.5 Android Kotlin 工程
需要 Android SDK Platform 35 + JDK 17：
```bash
cd android-robot
./gradlew :app:assembleDebug
```
默认后端地址 `http://10.0.2.2:8081/api`（模拟器访问宿主机），真机在 `ApiClient.kt` 改为电脑局域网 IP。

### 4.6 真实截图复现
在后端 + MySQL + Redis + H5(5174) + 模拟器(8082) 均启动后：
```bash
node docs/capture.mjs
```
使用本机 Chrome headless + CDP 生成 `docs/screenshots/01~04.png`。

## 5. 真实截图（后端 + MySQL + Redis 真跑，无头浏览器采集）

### 家属端 H5（大字适老模式开启，真实后端状态与最近血压）
![家属端 H5](docs/screenshots/01-family-h5.png)

### 护理员端 H5（真实任务列表、接单/提交记录入口）
![护理员端 H5](docs/screenshots/02-caregiver-h5.png)

### 机器人 Web 模拟器首页（大字三入口、防误触提示）
![机器人模拟器](docs/screenshots/03-robot-simulator.png)

### 语音查血压结果（Web Speech API / 文本兜底 → 后端规则解析 → TTS 播报文本）
![语音查血压结果](docs/screenshots/04-voice-bp-result.png)

## 6. 验证证据

- **后端集成测试**：`mvn test` → `Tests run: 7, Failures: 0, Errors: 0, Skipped: 0`，真连 MySQL 与 Redis，覆盖系统健康检查、用户 CRUD、订单状态机、健康上报与 Redis 最新值缓存、预约 SETNX 防重复、护理任务接单+服务记录、语音查血压意图。测试事务回滚，不污染演示 seed。
- **三端构建**：`npm run build:h5`、`npm run build:mp-weixin`、`npm run build:mp-alipay` 均 `DONE Build complete.`
- **真联调 curl 证据**：`docs/curl-evidence.txt`（10 组真实响应，含重复预约 HTTP 409 与 Redis 缓存内容）。
- **Gradle Wrapper**：`./gradlew --version` 输出 Gradle 8.9 (Launcher JVM 17.0.14)，Wrapper 可执行。

## 7. 诚实边界与遗留问题

1. **原型定位**：语音意图为规则+关键词解析（`engine: rule-keywords-prototype`），不接入大模型；测量值仅作演示，不构成医疗诊断依据。
2. **亲情通话**：Android 与模拟器均为入口占位，带防误触二次确认/长按确认，不接通真实通话。
3. **Android 编译**：本机（macOS）未安装 Android SDK（`ANDROID_HOME` 未设置、无 `~/Library/Android/sdk`），执行 `./gradlew :app:compileDebugKotlin` 报错 `SDK location not found`。工程源码、Manifest、布局、Gradle Wrapper 均完整，需在具备 Android SDK 35 的环境编译验证。
4. **MySQL 版本说明**：`docker-compose.yml` 按 JD 使用 `mysql:8.0`；本机 Docker daemon 未运行，真跑验证使用的是 Homebrew 本机 MySQL `26.10.0`（兼容 MySQL 8 协议与 SQL）与本地 Redis `8.12.0`，端口 3307/6380 隔离，避免干扰其他任务。截图与测试证据均来自该真实实例。
5. **小程序构建**：三端构建均通过，但微信小程序/支付宝小程序未在真机开发者工具中运行（需要各自 AppID 与开发者工具）；H5 为可运行演示端。
6. **公开演示链接**：未部署公网只读演示，本地按第 4 节启动即可完整体验；避免公开写入接口被滥用。
7. **隐私**：无真实姓名、电话、身份证、token、Cookie 或凭证采集；所有配置为本地演示占位值。
