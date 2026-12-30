-- 生产级 SaaS 补齐迁移：租户管理、账号与 RBAC、操作审计日志（幂等，可重复执行）
-- 演示账号仅属于演示租户 T-DEMO-001；平台管理员账号密码不入库，由后端启动时读取环境变量初始化。
USE eldercare;

CREATE TABLE IF NOT EXISTS sys_tenant (
  tenant_id VARCHAR(32) NOT NULL PRIMARY KEY COMMENT '租户编号，白名单字符 [A-Za-z0-9_-]',
  name VARCHAR(128) NOT NULL COMMENT '租户名称',
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/DISABLED',
  is_demo TINYINT NOT NULL DEFAULT 0 COMMENT '1=演示租户（定时重置仅清理此类租户）',
  contact_name VARCHAR(64) DEFAULT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_tenant_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS sys_account (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id VARCHAR(32) NOT NULL COMMENT '所属租户；登录与平台管理跨租户查询时必须显式校验',
  username VARCHAR(64) NOT NULL UNIQUE COMMENT '登录名',
  password_hash VARCHAR(160) NOT NULL COMMENT 'PBKDF2WithHmacSHA256 盐值哈希，不保存明文',
  role VARCHAR(32) NOT NULL COMMENT 'PLATFORM_ADMIN/TENANT_ADMIN/STAFF/VIEWER',
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/DISABLED',
  display_name VARCHAR(64) DEFAULT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_account_tenant (tenant_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS sys_audit_log (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id VARCHAR(32) NOT NULL COMMENT '操作所属租户，受 MyBatis-Plus 行级过滤保护',
  actor VARCHAR(64) NOT NULL COMMENT '操作账号（脱敏后）',
  role VARCHAR(32) DEFAULT NULL,
  action VARCHAR(64) NOT NULL COMMENT 'HTTP_METHOD /api/path 或业务动作',
  target VARCHAR(128) DEFAULT NULL,
  http_status INT DEFAULT NULL,
  result VARCHAR(16) NOT NULL COMMENT 'SUCCESS/DENIED/FAILED',
  detail VARCHAR(500) DEFAULT NULL COMMENT '脱敏后的摘要，禁止写入密码/token',
  client_ip VARCHAR(64) DEFAULT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_audit_tenant_time (tenant_id, created_at DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 仅演示租户：公开演示账号（无平台权限、无跨租户权限）
INSERT IGNORE INTO sys_tenant (tenant_id, name, status, is_demo, contact_name) VALUES
('T-DEMO-001', '智慧养老演示租户', 'ACTIVE', 1, '演示 Coordinator');

INSERT IGNORE INTO sys_account (tenant_id, username, password_hash, role, status, display_name) VALUES
('T-DEMO-001', 'demo',
 'pbkdf2$120000$/LQW4Vy1jElDHkoP9YTADQ==$tObjc808AJ6JP5TtDfoCmAAdMDKdBWmoMB8GnvZ+7Yc=',
 'STAFF', 'ACTIVE', '演示业务账号'),
('T-DEMO-001', 'viewer',
 'pbkdf2$120000$71NZxrEnZSQmGxgU1lIOTQ==$9mUY1KQ8XOOHRxxoIBHPYB8mKjIHMlgP97qxC+idT04=',
 'VIEWER', 'ACTIVE', '演示只读账号');
