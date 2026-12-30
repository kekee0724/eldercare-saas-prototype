# 智慧养老原型技术设计稿（Gemini 网页版，2026-12-30）
会话 https://gemini.google.com/app/1e5a58e974cbe53e（访客模式生成）

架构：uni-app 微信/支付宝/H5 家属+护理员；Android 原生机器人大字语音防误触；Nginx 网关 JWT+tenant_id；Spring Boot 模块化单体 Java+MyBatis；Docker Compose Nginx+Boot+MySQL8+Redis；共享库 tenant_id 隔离；Redis 幂等/语音状态机/最近血压缓存 health:bp:latest:{tenant}:{elder} 写时失效/接单锁限流。角色 FAMILY/CAREGIVER/ELDER/ADMIN，家属限 family_elder_rel，护理员限自己任务，强制 tenant_id。降级 ASR>4s 大字按钮、TTS 失败大字卡、RTC 异常纯语音。

模块：auth/org-user/service-order/health-family/voice-ai（QUERY_LATEST_BP）。
表：org_tenant, sys_user, elder_profile, family_elder_rel, caregiver_profile, robot_device, service_item, service_order(PENDING/ACCEPTED/IN_SERVICE/COMPLETED/CANCELLED), care_task, service_record, health_metric_record(索引 tenant,elder,metric,measured_at DESC), family_contact, call_record。通用 id/tenant_id/created/updated/is_deleted。
接口 /api/v1 {code,message,data}：auth login/robot bind/refresh；services；orders CRUD cancel idemKey；care-tasks accept/start/record；health blood-pressure POST/latest/history；voice/query deviceCode sessionId reqSeq transcript 返回 intent spokenText cardData；contacts；calls initiate/status。
语音链路：唤醒→录音8s→ASR→意图→查最近血压→播报时间+收缩/舒张+心率→大字卡；状态机 IDLE/RECORDING/ASR/ROUTING/TTS/SPEAKING/NO_DATA/ERROR；防抖500ms，Redis deviceCode+reqSeq 5s 幂等；时延文本<1.2s 全链路2-3.5s。
适老：核心28-36sp 正文22-26 辅助≥18，对比4.5:1，按钮64-72dp 热区56 间距16-24，紧急长按1.5s二次确认，语速0.85-0.95，离线缓存最近血压。
演示数据全虚构，验收覆盖权限隔离/预约查单/接单记录/语音播报/降级/多端一致/适老指标。

## JD截图对照补充（Gemini登录会话 b8cb12bb99e3dc54）
P0 AI辅助研发/Vibe Coding规范+AI代码审查清单；P0 Android本地持久化离线队列重连幂等；P1 IoT血压Mock接入接口；P1 小程序提审双端发布检查；P2 Git/CI最小示意；P2 Node/Python Mock脚本定位。演示5-7分钟映射职责1-5。
