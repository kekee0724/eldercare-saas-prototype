-- 智慧养老 JD 原型：MySQL 8 表结构（全部为演示数据）
CREATE DATABASE IF NOT EXISTS eldercare DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE eldercare;

DROP TABLE IF EXISTS notification;
DROP TABLE IF EXISTS iot_device;
DROP TABLE IF EXISTS care_task;
DROP TABLE IF EXISTS service_order;
DROP TABLE IF EXISTS appointment;
DROP TABLE IF EXISTS health_record;
DROP TABLE IF EXISTS sys_user;

CREATE TABLE sys_user (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(64) NOT NULL COMMENT '演示名称',
  role VARCHAR(20) NOT NULL COMMENT 'ELDER/FAMILY/CAREGIVER',
  contact_code VARCHAR(32) DEFAULT NULL COMMENT '演示编号，非真实联系方式',
  address VARCHAR(255) DEFAULT NULL,
  remark VARCHAR(255) DEFAULT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  tenant_id VARCHAR(32) NOT NULL DEFAULT 'T-DEMO-001' COMMENT '租户隔离字段（单租户 seed，MyBatis-Plus TenantLineInnerInterceptor 自动过滤）',
  INDEX idx_user_role (role), INDEX idx_sys_user_tenant (tenant_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE service_order (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  order_no VARCHAR(40) NOT NULL UNIQUE,
  family_user_id BIGINT NOT NULL,
  elder_user_id BIGINT NOT NULL,
  caregiver_user_id BIGINT DEFAULT NULL,
  service_type VARCHAR(64) NOT NULL,
  time_slot VARCHAR(64) NOT NULL,
  address VARCHAR(255) NOT NULL,
  status VARCHAR(24) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/ACCEPTED/IN_SERVICE/COMPLETED',
  remark VARCHAR(255) DEFAULT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  tenant_id VARCHAR(32) NOT NULL DEFAULT 'T-DEMO-001' COMMENT '租户隔离字段（单租户 seed，MyBatis-Plus TenantLineInnerInterceptor 自动过滤）',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_order_status (status),
  INDEX idx_order_elder (elder_user_id), INDEX idx_service_order_tenant (tenant_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE health_record (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  elder_user_id BIGINT NOT NULL,
  record_type VARCHAR(24) NOT NULL COMMENT 'BLOOD_PRESSURE/HEART_RATE/BLOOD_GLUCOSE',
  systolic SMALLINT DEFAULT NULL COMMENT '收缩压 mmHg',
  diastolic SMALLINT DEFAULT NULL COMMENT '舒张压 mmHg',
  heart_rate SMALLINT DEFAULT NULL COMMENT '心率 bpm',
  glucose_value DECIMAL(5,2) DEFAULT NULL COMMENT '血糖 mmol/L',
  measured_at DATETIME NOT NULL,
  source VARCHAR(32) NOT NULL DEFAULT 'DEMO',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  tenant_id VARCHAR(32) NOT NULL DEFAULT 'T-DEMO-001' COMMENT '租户隔离字段（单租户 seed，MyBatis-Plus TenantLineInnerInterceptor 自动过滤）',
  INDEX idx_health_elder_type_time (elder_user_id, record_type, measured_at DESC), INDEX idx_health_record_tenant (tenant_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE appointment (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  request_key VARCHAR(80) NOT NULL UNIQUE COMMENT '幂等键，配合 Redis SETNX 防重复提交',
  elder_user_id BIGINT NOT NULL,
  family_user_id BIGINT NOT NULL,
  service_type VARCHAR(64) NOT NULL,
  service_date DATE NOT NULL,
  time_slot VARCHAR(64) NOT NULL,
  address VARCHAR(255) NOT NULL,
  remark VARCHAR(255) DEFAULT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'BOOKED',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  tenant_id VARCHAR(32) NOT NULL DEFAULT 'T-DEMO-001' COMMENT '租户隔离字段（单租户 seed，MyBatis-Plus TenantLineInnerInterceptor 自动过滤）',
  INDEX idx_appointment_elder (elder_user_id, service_date), INDEX idx_appointment_tenant (tenant_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE care_task (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  order_id BIGINT DEFAULT NULL,
  caregiver_user_id BIGINT NOT NULL,
  elder_user_id BIGINT NOT NULL,
  service_type VARCHAR(64) NOT NULL,
  due_time DATETIME NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'ASSIGNED' COMMENT 'ASSIGNED/ACCEPTED/COMPLETED',
  service_note VARCHAR(500) DEFAULT NULL,
  systolic SMALLINT DEFAULT NULL,
  diastolic SMALLINT DEFAULT NULL,
  heart_rate SMALLINT DEFAULT NULL,
  glucose_value DECIMAL(5,2) DEFAULT NULL,
  completed_at DATETIME DEFAULT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  tenant_id VARCHAR(32) NOT NULL DEFAULT 'T-DEMO-001' COMMENT '租户隔离字段（单租户 seed，MyBatis-Plus TenantLineInnerInterceptor 自动过滤）',
  INDEX idx_task_caregiver_status (caregiver_user_id, status), INDEX idx_care_task_tenant (tenant_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 补充 12：IoT 设备注册表（在线状态以 Redis TTL 心跳键为准，本表记录最后心跳时间）
CREATE TABLE IF NOT EXISTS iot_device (
  device_id VARCHAR(64) NOT NULL PRIMARY KEY,
  elder_user_id BIGINT NOT NULL,
  device_type VARCHAR(32) NOT NULL DEFAULT 'BLOOD_PRESSURE_MONITOR',
  model VARCHAR(64) DEFAULT NULL,
  last_heartbeat_at DATETIME DEFAULT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  tenant_id VARCHAR(32) NOT NULL DEFAULT 'T-DEMO-001' COMMENT '租户隔离字段（单租户 seed，MyBatis-Plus TenantLineInnerInterceptor 自动过滤）',
  INDEX idx_iot_device_elder (elder_user_id), INDEX idx_iot_device_tenant (tenant_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 补充 12：异常阈值告警的家属站内通知记录（非短信/APP 推送，诚实标注）
CREATE TABLE IF NOT EXISTS notification (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  family_user_id BIGINT NOT NULL,
  elder_user_id BIGINT NOT NULL,
  device_id VARCHAR(64) DEFAULT NULL,
  alert_type VARCHAR(32) NOT NULL COMMENT 'BLOOD_PRESSURE_HIGH/BLOOD_PRESSURE_LOW',
  severity VARCHAR(16) NOT NULL DEFAULT 'WARN',
  title VARCHAR(128) NOT NULL,
  content VARCHAR(500) NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'UNREAD',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  tenant_id VARCHAR(32) NOT NULL DEFAULT 'T-DEMO-001' COMMENT '租户隔离字段（单租户 seed，MyBatis-Plus TenantLineInnerInterceptor 自动过滤）',
  INDEX idx_notification_family (family_user_id, created_at DESC), INDEX idx_notification_tenant (tenant_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 补充 16：安伴亲情通话演示家属联系人名单（仅姓名/关系/演示胶囊，不含真实联系方式）
CREATE TABLE IF NOT EXISTS family_contact (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  elder_user_id BIGINT NOT NULL,
  family_user_id BIGINT NOT NULL,
  relation VARCHAR(32) NOT NULL COMMENT '演示关系称谓',
  contact_code VARCHAR(32) DEFAULT NULL COMMENT '演示编号，非真实联系方式',
  demo_tag VARCHAR(16) NOT NULL DEFAULT '演示' COMMENT '前端展示的演示胶囊文案',
  sort_order INT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_family_contact_pair (elder_user_id, family_user_id),
  INDEX idx_family_contact_elder (tenant_id, elder_user_id, sort_order),
  tenant_id VARCHAR(32) NOT NULL DEFAULT 'T-DEMO-001' COMMENT '租户隔离字段'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 补充 16：亲情通话防误触确认后的演示通话记录（RTC 未接通，仅落库演示记录）
CREATE TABLE IF NOT EXISTS family_call_record (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  elder_user_id BIGINT NOT NULL,
  family_contact_id BIGINT NOT NULL,
  family_user_id BIGINT NOT NULL,
  family_name VARCHAR(64) NOT NULL,
  relation VARCHAR(32) NOT NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'DEMO_PLACEHOLDER' COMMENT 'DEMO_PLACEHOLDER=演示入口占位，未接通真实通话',
  notice VARCHAR(255) NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_family_call_elder (tenant_id, elder_user_id, created_at DESC),
  tenant_id VARCHAR(32) NOT NULL DEFAULT 'T-DEMO-001' COMMENT '租户隔离字段'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 补充 21：老人多机构绑定关系（多对多，phone × tenant_id → elder_user_id，last_used_at 记录默认上次机构）
CREATE TABLE IF NOT EXISTS elder_tenant_binding (
  phone VARCHAR(32) NOT NULL COMMENT '预绑定手机号',
  tenant_id VARCHAR(32) NOT NULL COMMENT '机构租户标识',
  elder_user_id BIGINT NOT NULL COMMENT '该机构下的长辈档案编号',
  family_user_id BIGINT DEFAULT NULL COMMENT '该机构下的家属档案编号',
  last_used_at DATETIME DEFAULT NULL COMMENT '最近一次登录/切换时间，用于默认上次机构',
  sort_order INT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (phone, tenant_id),
  INDEX idx_etb_elder (tenant_id, elder_user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 生产级 SaaS 表（租户/账号 RBAC/审计日志）见同目录 production.sql，初始化时一并执行

-- IoT 上报幂等：requestId + 载荷摘要；同键同摘要重放不产生副作用，同键异摘要建异常工单
CREATE TABLE IF NOT EXISTS iot_ingest_request (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id VARCHAR(32) NOT NULL DEFAULT 'T-DEMO-001',
  request_id VARCHAR(128) NOT NULL,
  payload_digest VARCHAR(64) NOT NULL COMMENT '规范化载荷 SHA-256',
  device_id VARCHAR(64) NOT NULL,
  elder_user_id BIGINT NOT NULL,
  health_record_id BIGINT DEFAULT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'ACCEPTED' COMMENT 'ACCEPTED/CONFLICT',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_iot_ingest_tenant_request (tenant_id, request_id),
  INDEX idx_iot_ingest_device (tenant_id, device_id, created_at DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS iot_exception_ticket (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id VARCHAR(32) NOT NULL DEFAULT 'T-DEMO-001',
  request_id VARCHAR(128) NOT NULL,
  device_id VARCHAR(64) NOT NULL,
  elder_user_id BIGINT NOT NULL,
  reason VARCHAR(64) NOT NULL COMMENT 'REQUEST_ID_PAYLOAD_CONFLICT',
  expected_digest VARCHAR(64) NOT NULL,
  actual_digest VARCHAR(64) NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'OPEN' COMMENT 'OPEN/RESOLVED',
  resolution VARCHAR(500) DEFAULT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  resolved_at DATETIME DEFAULT NULL,
  UNIQUE KEY uk_iot_ticket_conflict (tenant_id, request_id, actual_digest),
  INDEX idx_iot_ticket_status (tenant_id, status, created_at DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
