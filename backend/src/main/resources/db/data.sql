-- 演示 seed：全部为虚构代号与虚构测量值，不含任何真实个人信息
-- 单租户 seed：tenant_id 统一为 T-DEMO-001，用于演示 MyBatis-Plus 租户行级过滤
USE eldercare;

INSERT INTO sys_user (id, name, role, contact_code, address, remark, tenant_id) VALUES
(1, '演示老人甲', 'ELDER', 'DEMO-E-001', '演示小区 1 号楼 101', '虚构演示数据', 'T-DEMO-001'),
(2, '演示家属乙', 'FAMILY', 'DEMO-F-001', '演示小区 1 号楼 101', '虚构演示数据', 'T-DEMO-001'),
(3, '演示护理员丙', 'CAREGIVER', 'DEMO-C-001', '演示服务站 A', '虚构演示数据', 'T-DEMO-001'),
(4, '演示老人丁', 'ELDER', 'DEMO-E-002', '演示小区 2 号楼 202', '虚构演示数据', 'T-DEMO-001'),
(5, '演示家属戊', 'FAMILY', 'DEMO-F-002', '演示小区 2 号楼 202', '虚构演示数据', 'T-DEMO-001');

INSERT INTO health_record (id, elder_user_id, record_type, systolic, diastolic, heart_rate, glucose_value, measured_at, source, tenant_id) VALUES
(1, 1, 'BLOOD_PRESSURE', 132, 82, NULL, NULL, '2026-12-28 08:30:00', 'DEMO', 'T-DEMO-001'),
(2, 1, 'BLOOD_PRESSURE', 136, 84, NULL, NULL, '2026-12-29 08:30:00', 'DEMO', 'T-DEMO-001'),
(3, 1, 'BLOOD_PRESSURE', 138, 86, NULL, NULL, '2026-12-30 08:30:00', 'DEMO', 'T-DEMO-001'),
(4, 1, 'HEART_RATE', NULL, NULL, 76, NULL, '2026-12-30 08:32:00', 'DEMO', 'T-DEMO-001'),
(5, 1, 'BLOOD_GLUCOSE', NULL, NULL, NULL, 5.80, '2026-12-30 07:40:00', 'DEMO', 'T-DEMO-001'),
(6, 4, 'BLOOD_PRESSURE', 128, 78, NULL, NULL, '2026-12-29 09:10:00', 'DEMO', 'T-DEMO-001'),
(7, 4, 'BLOOD_PRESSURE', 130, 80, NULL, NULL, '2026-12-30 09:10:00', 'DEMO', 'T-DEMO-001');

INSERT INTO service_order (id, order_no, family_user_id, elder_user_id, caregiver_user_id, service_type, time_slot, address, status, remark, tenant_id) VALUES
(1, 'EC-20261230-0001', 2, 1, 3, '助浴护理', '2026-12-30 14:00-15:00', '演示小区 1 号楼 101', 'IN_SERVICE', '虚构演示订单', 'T-DEMO-001'),
(2, 'EC-20261230-0002', 2, 1, NULL, '康复按摩', '2026-12-31 09:00-10:00', '演示小区 1 号楼 101', 'PENDING', '虚构演示订单', 'T-DEMO-001'),
(3, 'EC-20261229-0003', 5, 4, 3, '上门测血压', '2026-12-29 10:00-11:00', '演示小区 2 号楼 202', 'COMPLETED', '虚构演示订单', 'T-DEMO-001');

INSERT INTO appointment (id, request_key, elder_user_id, family_user_id, service_type, service_date, time_slot, address, remark, status, tenant_id) VALUES
(1, 'demo-key-001', 1, 2, '助浴护理', '2026-12-31', '09:00-10:00', '演示小区 1 号楼 101', '虚构演示预约', 'BOOKED', 'T-DEMO-001'),
(2, 'demo-key-002', 4, 5, '上门测血压', '2026-12-31', '14:00-15:00', '演示小区 2 号楼 202', '虚构演示预约', 'BOOKED', 'T-DEMO-001');

INSERT INTO care_task (id, order_id, caregiver_user_id, elder_user_id, service_type, due_time, status, service_note, tenant_id) VALUES
(1, 1, 3, 1, '助浴护理', '2026-12-30 14:00:00', 'ACCEPTED', '待提交服务记录', 'T-DEMO-001'),
(2, NULL, 3, 4, '上门测血压', '2026-12-30 16:00:00', 'ASSIGNED', '待接单', 'T-DEMO-001');
