# 全业务流程真实测试证据（2026-12-31）

- 测试时间：2026-12-31 02:56:16（Asia/Shanghai）
- 目标环境：`https://eldercare.0520888.xyz`（公网真实后端 + MySQL + Redis）
- 测试租户：`T-FLOW-20261231`（全流程验收演示机构 · 隔离测试，测试后已停用并清零）
- 结果：**54 PASS / 0 FAIL**；证据脱敏，不含令牌、验证码、Cookie 或任何真实凭证。

## 口径说明

1. 主业务流全部通过公网真接口完成；`sys_account` 测试角色账号与关联订单的 `ASSIGNED` 护理任务属于新建隔离租户的测试准备，仅写测试租户，测试结束完整清理。
2. 演示系统中家属/护工以 `STAFF` 系统账号进入 H5 对应端，业务身份由 `sys_user` 的 `FAMILY` / `CAREGIVER` 档案体现；老人本人以 `ELDER` 系统账号登录，仅可只读查询与语音助手。
3. 新租户非公开演示目录租户，`elderProfileFor` 不返回绑定档案，因此老人本人查询显式传本租户绑定老人编号；租户归属由 JWT `tid` 与 MyBatis-Plus 行级拦截器强制保证，跨租户读取在异常分支中验证为 404。
4. 测试租户停用后有少量 Redis 临时键（预约防重锁、按测试老人 ID 分键的最新缓存）随 TTL 自然过期，不指向主链路老人，不影响 `138/86` 基线。
5. 诚实边界：健康最新值缓存键当前为 `eldercare:health:latest:{recordType}:{elderUserId}`，未包含 `tenant_id`；本轮跨租户验收使用带行级过滤的列表/用户/订单接口，未跨租户调用最新值缓存接口。后续加固建议将 `tenant_id` 纳入缓存键。

## 0. 基线

| 结果 | 步骤 | 方法 | 路径 | 状态码 | 脱敏证据摘要 |
| --- | --- | --- | --- | --- | --- |
| PASS | 公网健康检查 | `GET` | `/api/system/health` | 200 | status=UP, mysql=UP, redis=UP |
| PASS | 主链路演示身份登录 | `POST` | `/api/auth/login` | 200 | tenantId=T-DEMO-001, role=STAFF（令牌不打印） |
| PASS | 主链路血压基线 | `GET` | `/api/health/elder/1/latest?recordType=BLOOD_PRESSURE` | 200 | 梁秀兰血压基线 138/86 |
| INFO | 主链路数据计数快照 | - | - | - | T-DEMO-001 sys_user=7, service_order=3, appointment=4 |

## 1. 租户开通

| 结果 | 步骤 | 方法 | 路径 | 状态码 | 脱敏证据摘要 |
| --- | --- | --- | --- | --- | --- |
| PASS | 平台创建隔离演示机构 | `POST` | `/api/platform/tenants` | 200 | tenantId=T-FLOW-20261231, status=ACTIVE, adminUsername=flow_admin_025622 |
| PASS | 新租户管理员登录 | `POST` | `/api/auth/login` | 200 | tenantId=T-FLOW-20261231, role=TENANT_ADMIN（令牌不打印） |
| INFO | 测试租户角色账号初始化 | - | - | - | 仅向新建隔离租户 sys_account 插入 3 个测试账号（家属/护工/长辈），密码哈希复用公开演示账号，证据不含任何凭证 |
| PASS | 家属账号登录 | `POST` | `/api/auth/login` | 200 | tenantId=T-FLOW-20261231, username=flow_family_025627, role=STAFF |
| PASS | 护工账号登录 | `POST` | `/api/auth/login` | 200 | tenantId=T-FLOW-20261231, username=flow_caregiver_025627, role=STAFF |
| PASS | 老人本人账号登录 | `POST` | `/api/auth/login` | 200 | tenantId=T-FLOW-20261231, username=flow_elder_025627, role=ELDER |
| PASS | 创建 ELDER 业务档案 | `POST` | `/api/users` | 200 | userId=200, role=ELDER, tenantId=T-FLOW-20261231 |
| PASS | 创建 FAMILY 业务档案 | `POST` | `/api/users` | 200 | userId=201, role=FAMILY, tenantId=T-FLOW-20261231 |
| PASS | 创建 CAREGIVER 业务档案 | `POST` | `/api/users` | 200 | userId=202, role=CAREGIVER, tenantId=T-FLOW-20261231 |

## 2. 家属预约

| 结果 | 步骤 | 方法 | 路径 | 状态码 | 脱敏证据摘要 |
| --- | --- | --- | --- | --- | --- |
| PASS | 家属提交预约 | `POST` | `/api/appointments` | 200 | appointmentId=170, requestKey=FLOW-20261231025637-1231, status=BOOKED, serviceDate=2026-12-31 |

## 2. 家属下单

| 结果 | 步骤 | 方法 | 路径 | 状态码 | 脱敏证据摘要 |
| --- | --- | --- | --- | --- | --- |
| PASS | 家属创建服务订单 | `POST` | `/api/orders` | 200 | orderId=169, orderNo=EC-20261231-C45717, status=PENDING, familyUserId=201, elderUserId=200 |

## 3. 护工服务

| 结果 | 步骤 | 方法 | 路径 | 状态码 | 脱敏证据摘要 |
| --- | --- | --- | --- | --- | --- |
| INFO | 护理任务准备 | - | - | - | 在新租户内关联订单 EC-20261231-C45717 建立 ASSIGNED 护理任务 taskId=153（仅测试租户 DB 准备） |
| PASS | 护工接单 | `POST` | `/api/care-tasks/153/accept` | 200 | taskStatus=ACCEPTED, caregiverUserId=202 |
| PASS | 接单后订单状态 | `GET` | `/api/orders/169` | 200 | orderNo=EC-20261231-C45717, status=ACCEPTED, caregiverUserId=202 |
| PASS | 开始服务 | `POST` | `/api/orders/169/status` | 200 | orderNo=EC-20261231-C45717, status=IN_SERVICE |
| PASS | 提交服务记录并完成任务 | `POST` | `/api/care-tasks/153/record` | 200 | taskStatus=COMPLETED, serviceNote=全流程验收：完成助浴与陪伴，生命体征平稳, 132/82, 74bpm, 6.3mmol/L |
| PASS | 订单完成状态 | `GET` | `/api/orders/169` | 200 | orderNo=EC-20261231-C45717, status=COMPLETED, caregiverUserId=202 |

## 4. 安伴健康上报

| 结果 | 步骤 | 方法 | 路径 | 状态码 | 脱敏证据摘要 |
| --- | --- | --- | --- | --- | --- |
| PASS | 上报 BLOOD_PRESSURE | `POST` | `/api/iot/readings` | 200 | deviceId=FLOW-MONITOR-025649, recordType=BLOOD_PRESSURE, systolic=128, protocol=MQTT |
| PASS | 上报 BLOOD_GLUCOSE | `POST` | `/api/iot/readings` | 200 | deviceId=FLOW-MONITOR-025649, recordType=BLOOD_GLUCOSE, glucoseValue=6.1, protocol=MQTT |
| PASS | 上报 BLOOD_OXYGEN | `POST` | `/api/iot/readings` | 200 | deviceId=FLOW-MONITOR-025649, recordType=BLOOD_OXYGEN, spo2=98, protocol=MQTT |
| PASS | 上报 BODY_TEMPERATURE | `POST` | `/api/iot/readings` | 200 | deviceId=FLOW-MONITOR-025649, recordType=BODY_TEMPERATURE, temperature=36.5, protocol=MQTT |
| PASS | 上报 HEART_RATE | `POST` | `/api/iot/readings` | 200 | deviceId=FLOW-MONITOR-025649, recordType=HEART_RATE, heartRate=70, protocol=MQTT |

## 5. 老人本人查询

| 结果 | 步骤 | 方法 | 路径 | 状态码 | 脱敏证据摘要 |
| --- | --- | --- | --- | --- | --- |
| PASS | ELDER 身份读取最新 BLOOD_PRESSURE | `GET` | `/api/health/elder/200/latest?recordType=BLOOD_PRESSURE` | 200 | systolic=128（与上报 128 一致） |
| PASS | ELDER 语音/AI 查询 BLOOD_PRESSURE | `POST` | `/api/voice/query` | 200 | intent=LATEST_BLOOD_PRESSURE, answer 含 128, 声明=AI 生成说明：基于规则与关键词解析，数值来自数据库真实演示记录，非医疗诊断依据 |
| PASS | ELDER 身份读取最新 BLOOD_GLUCOSE | `GET` | `/api/health/elder/200/latest?recordType=BLOOD_GLUCOSE` | 200 | glucoseValue=6.1（与上报 6.1 一致） |
| PASS | ELDER 语音/AI 查询 BLOOD_GLUCOSE | `POST` | `/api/voice/query` | 200 | intent=LATEST_BLOOD_GLUCOSE, answer 含 6.1, 声明=AI 生成说明：基于规则与关键词解析，数值来自数据库真实演示记录，非医疗诊断依据 |
| PASS | ELDER 身份读取最新 BLOOD_OXYGEN | `GET` | `/api/health/elder/200/latest?recordType=BLOOD_OXYGEN` | 200 | spo2=98（与上报 98 一致） |
| PASS | ELDER 语音/AI 查询 BLOOD_OXYGEN | `POST` | `/api/voice/query` | 200 | intent=LATEST_BLOOD_OXYGEN, answer 含 98, 声明=AI 生成说明：基于规则与关键词解析，数值来自数据库真实演示记录，非医疗诊断依据 |
| PASS | ELDER 身份读取最新 BODY_TEMPERATURE | `GET` | `/api/health/elder/200/latest?recordType=BODY_TEMPERATURE` | 200 | temperature=36.5（与上报 36.5 一致） |
| PASS | ELDER 语音/AI 查询 BODY_TEMPERATURE | `POST` | `/api/voice/query` | 200 | intent=LATEST_BODY_TEMPERATURE, answer 含 36.5, 声明=AI 生成说明：基于规则与关键词解析，数值来自数据库真实演示记录，非医疗诊断依据 |
| PASS | ELDER 身份读取最新 HEART_RATE | `GET` | `/api/health/elder/200/latest?recordType=HEART_RATE` | 200 | heartRate=70（与上报 70 一致） |
| PASS | ELDER 语音/AI 查询 HEART_RATE | `POST` | `/api/voice/query` | 200 | intent=LATEST_HEART_RATE, answer 含 70, 声明=AI 生成说明：基于规则与关键词解析，数值来自数据库真实演示记录，非医疗诊断依据 |

## 6. 家属/后台一致

| 结果 | 步骤 | 方法 | 路径 | 状态码 | 脱敏证据摘要 |
| --- | --- | --- | --- | --- | --- |
| PASS | 家属视角订单状态 | `GET` | `/api/orders?elderUserId=200` | 200 | orderNo=EC-20261231-C45717, status=COMPLETED, caregiverUserId=202 |
| PASS | 家属视角预约记录 | `GET` | `/api/appointments?elderUserId=200` | 200 | appointmentId=170, 共 1 条预约, status=BOOKED |
| PASS | 家属视角健康记录 | `GET` | `/api/health/records?elderUserId=200&limit=50` | 200 | 共 8 条（含护工服务记录 3 条与安伴健康上报 5 条） |
| PASS | 后台(租户管理员视角)订单状态 | `GET` | `/api/orders` | 200 | orderNo=EC-20261231-C45717, status=COMPLETED |
| PASS | 后台(租户管理员视角)健康记录 | `GET` | `/api/health/records?elderUserId=200&limit=50` | 200 | 共 8 条, 血糖 6.1 出现 1 次 |
| PASS | 后台(平台管理令牌视角)订单状态 | `GET` | `/api/orders` | 200 | orderNo=EC-20261231-C45717, status=COMPLETED |
| PASS | 后台(平台管理令牌视角)健康记录 | `GET` | `/api/health/records?elderUserId=200&limit=50` | 200 | 共 8 条, 血糖 6.1 出现 1 次 |
| PASS | 护理任务服务记录 | `GET` | `/api/care-tasks?caregiverUserId=202` | 200 | taskId=153, status=COMPLETED, systolic=132, diastolic=82 |

## 7. 异常分支

| 结果 | 步骤 | 方法 | 路径 | 状态码 | 脱敏证据摘要 |
| --- | --- | --- | --- | --- | --- |
| PASS | 重复预约防重（同 requestKey） | `POST` | `/api/appointments` | 409 | message=重复预约请求已拦截（requestKey=FLOW-20261231025637-1231） |
| PASS | 非法状态流转拒绝（COMPLETED→ACCEPTED） | `POST` | `/api/orders/169/status` | 409 | message=非法状态流转: COMPLETED -> ACCEPTED |
| PASS | 非法状态流转拒绝（PENDING→COMPLETED 跳级） | `POST` | `/api/orders/170/status` | 409 | orderId=170, message=非法状态流转: PENDING -> COMPLETED |
| PASS | 越权拒绝：家属 JWT 伪造 X-Tenant-Id | `GET` | `/api/orders` | 403 | message=越权拒绝：X-Tenant-Id 与已认证租户不一致 |
| PASS | 越权拒绝：ELDER 身份执行业务写操作 | `POST` | `/api/orders` | 403 | message=越权拒绝：长辈本人身份仅可查询本人健康与语音助手 |
| PASS | 租户隔离：跨租户健康列表返回空集（不泄露主链路数据） | `GET` | `/api/health/records?elderUserId=1` | 200 | data=[]（空数组，MyBatis 行级过滤生效） |
| PASS | 租户隔离：跨租户读取主链路老人档案返回 404 | `GET` | `/api/users/1` | 404 | message=用户不存在: 1 |
| PASS | 租户隔离：跨租户读取主链路订单返回 404 | `GET` | `/api/orders/1` | 404 | message=订单不存在: 1 |
| PASS | 未认证访问拒绝 | `GET` | `/api/orders/169` | 401 | message=未认证：需要 *** 或有效的管理令牌 |

## 8. 隔离清理

| 结果 | 步骤 | 方法 | 路径 | 状态码 | 脱敏证据摘要 |
| --- | --- | --- | --- | --- | --- |
| PASS | 停用测试租户并吊销其 refresh token | `PUT` | `/api/platform/tenants/T-FLOW-20261231/status` | 200 | tenantId=T-FLOW-20261231, status=DISABLED |
| PASS | 测试租户数据清零且主链路计数不变 | `SQL(仅测试租户)` | `tenant_id=T-FLOW-20261231` | 0 | T-FLOW 残留=0; T-DEMO-001 sys_user=7(基线7), service_order=3(基线3), appointment=4(基线4) |
| PASS | 清理后公网健康 | `GET` | `/api/system/health` | 200 | status=UP, mysql=UP, redis=UP |
| PASS | 主链路血压基线 138/86 未被污染 | `GET` | `/api/health/elder/1/latest?recordType=BLOOD_PRESSURE` | 200 | 梁秀兰血压=138/86 |
| INFO | Redis 临时键说明 | - | - | - | 预约防重锁与按测试老人 ID 分键的健康最新缓存均随 TTL 自然过期，测试租户已停用且数据清零，不污染面试主链路 |

## 全链路一致性结论

- 订单流转：`PENDING → ACCEPTED → IN_SERVICE → COMPLETED`，订单号 `EC-20261231-C45717`，护工档案 `202`。
- 健康数据：护工服务记录写入 `132/82`、`74 bpm`、`6.3 mmol/L`；安伴健康上报 `128/78`、`6.1 mmol/L（空腹）`、`98%`、`36.5℃`、`70 bpm`。
- 老人本人 `ELDER` 身份最新缓存与 `/api/voice/query` 语音回答读到同一组上报数值，语音回复声明「数值来自数据库真实演示记录，非医疗诊断依据」。
- 家属视角、租户管理员后台与平台管理令牌后台看到的订单状态、护理任务服务记录与健康记录条数一致。
- 异常分支：重复预约 409、非法状态流转 409（回退与跳级各一）、伪造租户头 403、老人写操作 403、跨租户读取 404、未认证 401 均按预期拒绝。
- 清理复核：测试租户 `T-FLOW-20261231` 停用且数据清零，主链路演示租户 `T-DEMO-001` 用户/订单/预约计数不变，梁秀兰血压基线 `138/86` 未覆盖。
