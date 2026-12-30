# 第三方依赖许可与署名清单（THIRD-PARTY NOTICES）

本清单依据本机实际解析出的运行时依赖（`mvn dependency:list -DincludeScope=runtime` 与前端 `node_modules/*/package.json`）生成，覆盖后端 197 个唯一运行时 Maven 工件及前端构建依赖。所有第三方组件均**以独立包管理器依赖引入**，未复制、未改写、未内嵌其源码到本仓库。

## 1. 复用规则（补充五）

| 来源许可 | 允许做法 | 必须履行 |
| --- | --- | --- |
| MIT / Apache-2.0 / BSD / ISC | 经小乐授权，必要时可 clone 所需代码片段并按需修改 | 保留原文件版权头、许可全文与署名；在 `README.md` 第 13 节与本清单登记来源、版本、原许可与修改点 |
| GPL / LGPL / AGPL（含双许可的 GPL 分支） | **只借思路，不抄码**：仅参考架构、状态机、信息架构与交互逻辑，独立重写实现 | 不复制源文件、不照搬函数/常量/素材；以独立二进制依赖使用时按其许可原文与例外条款履行 |
| 公司专有代码（瑞谷拜特 reco 系、BiPark OA、Coach、SMIS、AcCloud 等） | 仅只读核查，借鉴架构思路与领域语义 | 不复制任何代码、配置、图片、APK 或业务数据；不开源公司资产 |

## 2. 参考来源（未复制代码或素材）

| 参考对象 | 借鉴内容 | 本项目处理 |
| --- | --- | --- |
| `/Volumes/software/workspace/WebProjects_/app-down`（瑞谷拜特 reco 系，`src/apps/home/index.tsx`、`src/assets/ipark.apk`、`exchange/step1-6`） | 移动端下载首页 + APK 直链 + 分步安装图文的信息架构 | `deploy/download/index.html`、内联 SVG 插画与 `deploy/download/qr.svg` 全部原创重写；未复制该公司代码、APK 或安装步骤图 |
| Coach OMS / BiPark OA / approvallist / SMIS SafetyManageTools / TreLoop / 康宝莱 / TongJin / AcCloud（详见 README 第 11 节） | 订单状态机、待办信息架构、工具调用链、三端组织、告警链路、多租户取舍 | 独立重写 `OrderService` / `CareTask` / `ElderCareAiTools` / `frontend-uniapp` / IoT 模拟器 / 租户隔离实现 |

## 3. 主要 Apache-2.0 依赖（保留署名）

| 组件 | 版本 | 许可 | 版权/署名 |
| --- | --- | --- | --- |
| Spring Boot（starter-web / starter-validation / starter-data-redis / starter-test / maven-plugin） | 3.5.0 | Apache-2.0 | Broadcom Inc. and contributors（原 VMware/Pivotal） |
| Spring Framework / Spring AI（spring-ai-starter-model-openai、spring-ai-bom） | 6.2.7 / 1.1.2 | Apache-2.0 | Broadcom Inc. and contributors |
| MyBatis-Plus（mybatis-plus-spring-boot3-starter、mybatis-plus-jsqlparser） | 3.5.19 | Apache-2.0 | baomidou.com and contributors |
| Erupt（erupt-spring-boot-starter、erupt-core、erupt-upms、erupt-web、erupt-security） | 2.5.0 | Apache-2.0 | Erupt contributors（https://www.erupt.xyz） |
| Netty / Lettuce / Jackson / SnakeYAML / Micrometer / Log4j-to-SLF4J / SLF4J API | 见 `mvn dependency:list` | Apache-2.0 / EPL-1.0 等 | 各上游 contributors |
| `@dcloudio/uni-app`、`@dcloudio/uni-h5`、`@dcloudio/uni-mp-*`、`@dcloudio/vite-plugin-uni` | 3.0.0-alpha-5040220261229001 | Apache-2.0 | DCloud |
| AndroidX `core-ktx` / `appcompat` / Material Components | 1.15.0 / 1.7.0 / 1.12.0 | Apache-2.0 | Android Open Source Project / Google LLC |

## 4. 主要 MIT / BSD / ISC 依赖（保留署名）

| 组件 | 许可 | 版权/署名 |
| --- | --- | --- |
| Vue 3.4.21、Vite 5.2.8 | MIT | Evan You、Vue contributors / Vite contributors |
| 前端其余依赖（402 个 MIT、18 个 ISC、5 个 BSD-3-Clause、4 个 BSD-2-Clause、24 个 Apache-2.0、CC0-1.0 / CC-BY-4.0 等） | 见各自 `package.json` | 各上游 contributors；`caniuse-lite` 为 CC-BY-4.0，`pako` 为 `(MIT AND Zlib)` |
| `qrcode`（Python，仅用于生成 `deploy/download/qr.svg` 的构建工具，不随应用运行） | BSD-3-Clause | Kazuhiko Arase and contributors |

## 5. GPL / LGPL 家族与弱 copyleft 依赖（诚实标注）

| 组件 | 版本 | 许可原文 | 使用方式与边界 |
| --- | --- | --- | --- |
| `com.mysql:mysql-connector-j` | 9.2.0（Maven 运行时依赖） | **The GNU General Public License, v2 with Universal FOSS Exception, v1.0** | 仅作为 JDBC 驱动以未修改的独立二进制依赖引入，未复制/改写其任何源码；本仓库代码未与之合并为衍生作品。依据 Universal FOSS Exception 允许与自由/开源软件链接；对外分发二进制包时须随附其 LICENSE 与 FOSS Exception 原文。 |
| `ch.qos.logback:logback-classic` / `logback-core` | 1.5.18 | LGPL-2.1-only | 作为 SLF4J 日志后端独立依赖引入，未修改源码，未复制代码；遵守 LGPL 关于动态链接与保留许可的要求。 |
| `com.github.jsqlparser:jsqlparser` | 5.4 | **LGPL-2.1 OR Apache-2.0（双许可）** | 由 MyBatis-Plus 传递引入，按 Apache-2.0 分支使用；未复制源码。 |
| `jakarta.annotation:jakarta.annotation-api`、`jakarta.transaction:jakarta.transaction-api` | 2.1.1 / 2.0.1 | **EPL-2.0 OR GPL-2.0 with Classpath Exception（双许可）** | 由 Spring Boot 传递引入，按 EPL-2.0 分支使用；未复制源码。 |

**结论**：本项目未 clone、未复制、未改写任何 GPL 家族项目源码；唯一强 copyleft 许可组件是官方 MySQL JDBC 驱动，且带 Universal FOSS Exception，以标准包管理器依赖引入。若后续需要借鉴 GPL 项目，严格遵循「只借思路不抄码」。

## 6. 许可原文链接

- MIT：https://opensource.org/licenses/MIT（本项目 `LICENSE`）
- Apache-2.0：https://www.apache.org/licenses/LICENSE-2.0
- BSD-3-Clause：https://opensource.org/licenses/BSD-3-Clause
- LGPL-2.1：https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html
- GPL-2.0 + Universal FOSS Exception：见 MySQL Connector/J 发行包内 `LICENSE` 文件
- EPL-2.0：https://www.eclipse.org/legal/epl-2.0/
