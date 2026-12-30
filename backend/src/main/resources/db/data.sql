-- 演示 seed：全部为演示姓名与演示测量值，不含任何真实个人信息
-- 单租户 seed：tenant_id 统一为 T-DEMO-001，用于演示 MyBatis-Plus 租户行级过滤
-- P0 更名：榕安邻里照护站 / 梁秀兰、郑瑞昌、邱国安；姓名旁「演示」标记由前端展示，不写入姓名字段
USE eldercare;

INSERT INTO sys_user (id, name, role, contact_code, address, remark, tenant_id) VALUES
(1, '梁秀兰', 'ELDER', 'DEMO-E-001', '榕安社区 1 号楼 101', '演示数据', 'T-DEMO-001'),
(2, '梁志远', 'FAMILY', 'DEMO-F-001', '榕安社区 1 号楼 101', '演示数据', 'T-DEMO-001'),
(3, '陈素琴', 'CAREGIVER', 'DEMO-C-001', '榕安邻里照护站', '演示数据', 'T-DEMO-001'),
(4, '郑瑞昌', 'ELDER', 'DEMO-E-002', '榕安社区 2 号楼 202', '演示数据', 'T-DEMO-001'),
(5, '郑海燕', 'FAMILY', 'DEMO-F-002', '榕安社区 2 号楼 202', '演示数据', 'T-DEMO-001'),
(6, '邱国安', 'ELDER', 'DEMO-E-003', '榕安社区 3 号楼 301', '演示数据', 'T-DEMO-001'),
(7, '邱文静', 'FAMILY', 'DEMO-F-003', '榕安社区 3 号楼 301', '演示数据', 'T-DEMO-001'),
(8, '梁秀英', 'FAMILY', 'DEMO-F-004', '榕安社区 1 号楼 101', '演示数据', 'T-DEMO-001'),
(9, '梁晓梅', 'FAMILY', 'DEMO-F-005', '榕安社区 5 号楼 502', '演示数据', 'T-DEMO-001');

-- 安伴亲情通话：梁秀兰的 3 位演示家属（姓名 + 关系 + 演示胶囊，不含真实联系方式）
INSERT INTO family_contact (id, elder_user_id, family_user_id, relation, contact_code, demo_tag, sort_order, tenant_id) VALUES
(1, 1, 2, '儿子', 'DEMO-F-001', '演示', 1, 'T-DEMO-001'),
(2, 1, 8, '女儿', 'DEMO-F-004', '演示', 2, 'T-DEMO-001'),
(3, 1, 9, '孙女', 'DEMO-F-005', '演示', 3, 'T-DEMO-001');

INSERT INTO health_record (id, elder_user_id, record_type, systolic, diastolic, heart_rate, glucose_value, measured_at, source, tenant_id) VALUES
(1, 1, 'BLOOD_PRESSURE', 132, 82, NULL, NULL, '2026-12-28 08:30:00', 'DEMO', 'T-DEMO-001'),
(2, 1, 'BLOOD_PRESSURE', 136, 84, NULL, NULL, '2026-12-29 08:30:00', 'DEMO', 'T-DEMO-001'),
(3, 1, 'BLOOD_PRESSURE', 138, 86, NULL, NULL, '2026-12-30 08:30:00', 'DEMO', 'T-DEMO-001'),
(4, 1, 'HEART_RATE', NULL, NULL, 76, NULL, '2026-12-30 08:32:00', 'DEMO', 'T-DEMO-001'),
(5, 1, 'BLOOD_GLUCOSE', NULL, NULL, NULL, 5.80, '2026-12-30 07:40:00', 'DEMO', 'T-DEMO-001'),
(6, 4, 'BLOOD_PRESSURE', 128, 78, NULL, NULL, '2026-12-29 09:10:00', 'DEMO', 'T-DEMO-001'),
(7, 4, 'BLOOD_PRESSURE', 130, 80, NULL, NULL, '2026-12-30 09:10:00', 'DEMO', 'T-DEMO-001');

INSERT INTO service_order (id, order_no, family_user_id, elder_user_id, caregiver_user_id, service_type, time_slot, address, status, remark, tenant_id) VALUES
(1, 'EC-20261230-0001', 2, 1, 3, '助浴护理', '2026-12-30 14:00-15:00', '榕安社区 1 号楼 101', 'IN_SERVICE', '演示订单', 'T-DEMO-001'),
(2, 'EC-20261230-0002', 2, 1, NULL, '康复按摩', '2026-12-31 09:00-10:00', '榕安社区 1 号楼 101', 'PENDING', '演示订单', 'T-DEMO-001'),
(3, 'EC-20261229-0003', 5, 4, 3, '上门测血压', '2026-12-29 10:00-11:00', '榕安社区 2 号楼 202', 'COMPLETED', '演示订单', 'T-DEMO-001');

INSERT INTO appointment (id, request_key, elder_user_id, family_user_id, service_type, service_date, time_slot, address, remark, status, tenant_id) VALUES
(1, 'demo-key-001', 1, 2, '助浴护理', '2026-12-31', '09:00-10:00', '榕安社区 1 号楼 101', '演示预约', 'BOOKED', 'T-DEMO-001'),
(2, 'demo-key-002', 4, 5, '上门测血压', '2026-12-31', '14:00-15:00', '榕安社区 2 号楼 202', '演示预约', 'BOOKED', 'T-DEMO-001');

INSERT INTO care_task (id, order_id, caregiver_user_id, elder_user_id, service_type, due_time, status, service_note, tenant_id) VALUES
(1, 1, 3, 1, '助浴护理', '2026-12-30 14:00:00', 'ACCEPTED', '待提交服务记录', 'T-DEMO-001'),
(2, NULL, 3, 4, '上门测血压', '2026-12-30 16:00:00', 'ASSIGNED', '待接单', 'T-DEMO-001');

-- 补充 21：梁秀兰多机构绑定（T-DEMO-001 默认上次机构；T-DEMO-002 独立档案与健康/通话/订单任务）
INSERT IGNORE INTO elder_tenant_binding (phone, tenant_id, elder_user_id, family_user_id, last_used_at, sort_order) VALUES
('13800000001', 'T-DEMO-001', 1, 2, CURRENT_TIMESTAMP, 1),
('13800000001', 'T-DEMO-002', 106, 107, NULL, 2);

INSERT IGNORE INTO sys_user (id, name, role, contact_code, address, remark, tenant_id) VALUES
(106, '梁秀兰', 'ELDER', 'DEMO2-E-003', '松和院区 1 号楼 101', '演示数据', 'T-DEMO-002'),
(107, '梁志远', 'FAMILY', 'DEMO2-F-003', '松和院区 1 号楼 101', '演示数据', 'T-DEMO-002'),
(108, '梁秀英', 'FAMILY', 'DEMO2-F-004', '松和院区 1 号楼 101', '演示数据', 'T-DEMO-002'),
(109, '陈素琴', 'CAREGIVER', 'DEMO2-C-002', '松和长者颐养中心', '演示数据', 'T-DEMO-002');

INSERT IGNORE INTO health_record
  (id, elder_user_id, record_type, systolic, diastolic, heart_rate, glucose_value,
   spo2, temperature, measured_at, source, tenant_id) VALUES
  (201, 106, 'BLOOD_PRESSURE', 124, 78, NULL, NULL, NULL, NULL, '2026-12-29 08:30:00', 'DEMO', 'T-DEMO-002'),
  (202, 106, 'BLOOD_PRESSURE', 122, 76, NULL, NULL, NULL, NULL, '2026-12-30 08:30:00', 'DEMO', 'T-DEMO-002'),
  (203, 106, 'HEART_RATE', NULL, NULL, 72, NULL, NULL, NULL, '2026-12-30 08:32:00', 'DEMO', 'T-DEMO-002'),
  (204, 106, 'BLOOD_GLUCOSE', NULL, NULL, NULL, 5.40, NULL, NULL, '2026-12-30 07:40:00', 'DEMO', 'T-DEMO-002'),
  (205, 106, 'BLOOD_OXYGEN', NULL, NULL, NULL, NULL, 98, NULL, '2026-12-30 08:35:00', 'DEMO', 'T-DEMO-002'),
  (206, 106, 'BODY_TEMPERATURE', NULL, NULL, NULL, NULL, NULL, 36.5, '2026-12-30 08:36:00', 'DEMO', 'T-DEMO-002');

INSERT IGNORE INTO family_contact
  (id, elder_user_id, family_user_id, relation, contact_code, demo_tag, sort_order, tenant_id) VALUES
  (101, 106, 107, '儿子', 'DEMO2-F-003', '演示', 1, 'T-DEMO-002'),
  (102, 106, 108, '女儿', 'DEMO2-F-004', '演示', 2, 'T-DEMO-002');

INSERT IGNORE INTO family_call_record
  (id, elder_user_id, family_contact_id, family_user_id, family_name, relation,
   status, notice, created_at, tenant_id) VALUES
  (101, 106, 101, 107, '梁志远', '儿子', 'DEMO_PLACEHOLDER',
   '亲情通话为演示入口占位，RTC 未接通，确认后仅写入演示通话记录，不会真的拨通电话',
   '2026-12-30 10:00:00', 'T-DEMO-002');

INSERT IGNORE INTO service_order
  (id, order_no, family_user_id, elder_user_id, caregiver_user_id, service_type,
   time_slot, address, status, remark, tenant_id) VALUES
  (201, 'EC2-20261231-0003', 107, 106, 109, '助浴护理',
   '2026-12-31 14:00-15:00', '松和院区 1 号楼 101', 'ACCEPTED', '演示订单', 'T-DEMO-002');

INSERT IGNORE INTO care_task
  (id, order_id, caregiver_user_id, elder_user_id, service_type,
   due_time, status, service_note, tenant_id) VALUES
  (201, 201, 109, 106, '助浴护理', '2026-12-31 14:00:00', 'ACCEPTED', '待提交服务记录', 'T-DEMO-002');
