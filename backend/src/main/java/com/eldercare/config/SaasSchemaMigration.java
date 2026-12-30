package com.eldercare.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 幂等多租户 SaaS 迁移：补齐微信绑定预留字段、公开演示目录表与双演示租户独立业务数据。
 * 只新增/补齐演示内容，不修改真实租户信息，也不覆盖平台管理员对租户状态的变更。
 */
@Component
public class SaasSchemaMigration implements ApplicationRunner {
    private static final String DEMO_PASSWORD_HASH =
            "pbkdf2$120000$/LQW4Vy1jElDHkoP9YTADQ==$tObjc808AJ6JP5TtDfoCmAAdMDKdBWmoMB8GnvZ+7Yc=";

    private final JdbcTemplate jdbc;

    public SaasSchemaMigration(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        ensureColumn("sys_tenant", "tenant_type", "VARCHAR(32) NOT NULL DEFAULT 'COMMUNITY_STATION'");
        ensureColumn("sys_tenant", "display_name", "VARCHAR(128) DEFAULT NULL");
        ensureColumn("sys_tenant", "demo_phone", "VARCHAR(32) DEFAULT NULL");
        ensureColumn("sys_tenant", "demo_code", "VARCHAR(16) DEFAULT NULL");
        ensureColumn("sys_tenant", "demo_role", "VARCHAR(32) DEFAULT NULL");
        ensureColumn("sys_tenant", "demo_username", "VARCHAR(64) DEFAULT NULL");
        ensureColumn("sys_tenant", "public_listed", "TINYINT NOT NULL DEFAULT 0");
        ensureColumn("sys_account", "phone", "VARCHAR(32) DEFAULT NULL");
        ensureColumn("sys_account", "wechat_openid", "VARCHAR(128) DEFAULT NULL");
        ensureColumn("sys_account", "wechat_unionid", "VARCHAR(128) DEFAULT NULL");

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS sys_tenant_directory (
                  tenant_id VARCHAR(32) NOT NULL PRIMARY KEY COMMENT '租户标识',
                  tenant_type VARCHAR(32) NOT NULL COMMENT 'COMMUNITY_STATION/CARE_FACILITY/HOME_SERVICE',
                  type_name VARCHAR(64) NOT NULL COMMENT '租户类型名称',
                  display_name VARCHAR(128) NOT NULL COMMENT '公开机构/社区名称',
                  community_label VARCHAR(128) NOT NULL COMMENT '所属社区或机构片区',
                  demo_phone VARCHAR(32) DEFAULT NULL COMMENT '虚构演示手机号',
                  demo_code VARCHAR(16) DEFAULT NULL COMMENT '仅演示租户使用的固定验证码',
                  demo_role VARCHAR(32) DEFAULT NULL COMMENT '演示登录后角色',
                  demo_username VARCHAR(64) DEFAULT NULL COMMENT '演示账号名',
                  public_listed TINYINT NOT NULL DEFAULT 1 COMMENT '1=允许公开只读列表展示',
                  sort_order INT NOT NULL DEFAULT 0,
                  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                  INDEX idx_directory_type (tenant_type, sort_order)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
                """);

        seedTenants();
        seedDirectory();
        seedAccounts();
        seedDemoTenantTwoData();
    }

    private void ensureColumn(String table, String column, String definition) {
        List<String> existing = jdbc.queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_schema = DATABASE() "
                        + "AND table_name = ? AND column_name = ?", String.class, table, column);
        if (existing.isEmpty()) {
            jdbc.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
        }
    }

    private void seedTenants() {
        jdbc.update("""
                INSERT IGNORE INTO sys_tenant
                  (tenant_id, name, status, is_demo, contact_name, tenant_type, display_name,
                   demo_phone, demo_code, demo_role, demo_username, public_listed)
                VALUES
                  ('T-DEMO-002', '康宁养老机构演示租户', 'ACTIVE', 1, '演示 Coordinator',
                   'CARE_FACILITY', '康宁养老机构', '13800000002', '246810', 'STAFF', 'demo2', 1),
                  ('T-DEMO-003', '安悦居家服务商演示租户', 'ACTIVE', 1, '演示 Coordinator',
                   'HOME_SERVICE', '安悦居家服务商', '13800000003', '246810', 'STAFF', 'demo3', 1),
                  ('T-DEMO-DISABLED', '旧演示社区养老站（已停用）', 'DISABLED', 1, '演示 Coordinator',
                   'COMMUNITY_STATION', '旧演示社区养老站', '13800000009', '246810', 'STAFF', 'demo_disabled', 1)
                """);
        // 仅补齐既有演示租户的公开展示字段，不触碰 status / is_demo / name
        jdbc.update("""
                UPDATE sys_tenant SET tenant_type='COMMUNITY_STATION',
                  display_name='青松社区养老站', demo_phone='13800000001', demo_code='246810',
                  demo_role='STAFF', demo_username='demo', public_listed=1
                WHERE tenant_id='T-DEMO-001'
                """);
        jdbc.update("""
                UPDATE sys_tenant SET tenant_type='CARE_FACILITY', display_name='康宁养老机构',
                  demo_phone='13800000002', demo_code='246810', demo_role='STAFF', demo_username='demo2',
                  public_listed=1 WHERE tenant_id='T-DEMO-002' AND public_listed=0
                """);
        jdbc.update("""
                UPDATE sys_tenant SET tenant_type='HOME_SERVICE', display_name='安悦居家服务商',
                  demo_phone='13800000003', demo_code='246810', demo_role='STAFF', demo_username='demo3',
                  public_listed=1 WHERE tenant_id='T-DEMO-003' AND public_listed=0
                """);
        jdbc.update("""
                UPDATE sys_tenant SET tenant_type='COMMUNITY_STATION', display_name='旧演示社区养老站',
                  demo_phone='13800000009', demo_code='246810', demo_role='STAFF', demo_username='demo_disabled',
                  public_listed=1 WHERE tenant_id='T-DEMO-DISABLED' AND public_listed=0
                """);
    }

    private void seedDirectory() {
        jdbc.update("""
                INSERT IGNORE INTO sys_tenant_directory
                  (tenant_id, tenant_type, type_name, display_name, community_label,
                   demo_phone, demo_code, demo_role, demo_username, public_listed, sort_order)
                VALUES
                  ('T-DEMO-001', 'COMMUNITY_STATION', '社区养老站', '青松社区养老站', '青松社区',
                   '13800000001', '246810', 'STAFF', 'demo', 1, 1),
                  ('T-DEMO-002', 'CARE_FACILITY', '养老机构', '康宁养老机构', '康宁院区',
                   '13800000002', '246810', 'STAFF', 'demo2', 1, 2),
                  ('T-DEMO-003', 'HOME_SERVICE', '居家服务商', '安悦居家服务商', '安悦服务片区',
                   '13800000003', '246810', 'STAFF', 'demo3', 1, 3),
                  ('T-DEMO-DISABLED', 'COMMUNITY_STATION', '社区养老站', '旧演示社区养老站', '旧演示社区',
                   '13800000009', '246810', 'STAFF', 'demo_disabled', 1, 4)
                """);
    }

    private void seedAccounts() {
        jdbc.update("UPDATE sys_account SET phone='13800000001' WHERE tenant_id='T-DEMO-001' AND username='demo' AND phone IS NULL");
        jdbc.update("""
                INSERT IGNORE INTO sys_account (tenant_id, username, password_hash, role, status, display_name, phone)
                VALUES
                  ('T-DEMO-002', 'demo2', ?, 'STAFF', 'ACTIVE', '康宁演示业务账号', '13800000002'),
                  ('T-DEMO-003', 'demo3', ?, 'STAFF', 'ACTIVE', '安悦演示业务账号', '13800000003'),
                  ('T-DEMO-DISABLED', 'demo_disabled', ?, 'STAFF', 'DISABLED', '停用演示业务账号', '13800000009')
                """, DEMO_PASSWORD_HASH, DEMO_PASSWORD_HASH, DEMO_PASSWORD_HASH);
    }

    /** 第二个演示租户的独立虚构业务数据；ID 从 101 起，与 T-DEMO-001 完全隔离。 */
    private void seedDemoTenantTwoData() {
        Map<String, Object> row = jdbc.queryForMap("SELECT COUNT(*) AS c FROM sys_user WHERE tenant_id='T-DEMO-002'");
        if (((Number) row.get("c")).intValue() > 0) return;

        jdbc.update("""
                INSERT IGNORE INTO sys_user (id, name, role, contact_code, address, remark, tenant_id) VALUES
                (101, '康宁演示老人甲', 'ELDER', 'DEMO2-E-001', '康宁院区 1 号楼 101', '虚构演示数据', 'T-DEMO-002'),
                (102, '康宁演示家属乙', 'FAMILY', 'DEMO2-F-001', '康宁院区 1 号楼 101', '虚构演示数据', 'T-DEMO-002'),
                (103, '康宁演示护理员丙', 'CAREGIVER', 'DEMO2-C-001', '康宁养老机构', '虚构演示数据', 'T-DEMO-002'),
                (104, '康宁演示老人丁', 'ELDER', 'DEMO2-E-002', '康宁院区 2 号楼 202', '虚构演示数据', 'T-DEMO-002')
                """);
        jdbc.update("""
                INSERT IGNORE INTO health_record
                  (id, elder_user_id, record_type, systolic, diastolic, heart_rate, glucose_value, measured_at, source, tenant_id) VALUES
                (101, 101, 'BLOOD_PRESSURE', 126, 78, NULL, NULL, '2026-12-28 08:00:00', 'DEMO', 'T-DEMO-002'),
                (102, 101, 'BLOOD_PRESSURE', 122, 76, NULL, NULL, '2026-12-29 08:00:00', 'DEMO', 'T-DEMO-002'),
                (103, 101, 'BLOOD_PRESSURE', 120, 74, NULL, NULL, '2026-12-30 08:00:00', 'DEMO', 'T-DEMO-002'),
                (104, 101, 'HEART_RATE', NULL, NULL, 68, NULL, '2026-12-30 08:05:00', 'DEMO', 'T-DEMO-002'),
                (105, 104, 'BLOOD_PRESSURE', 134, 82, NULL, NULL, '2026-12-30 09:00:00', 'DEMO', 'T-DEMO-002')
                """);
        jdbc.update("""
                INSERT IGNORE INTO service_order
                  (id, order_no, family_user_id, elder_user_id, caregiver_user_id, service_type, time_slot, address, status, remark, tenant_id) VALUES
                (101, 'EC2-20261230-0001', 102, 101, 103, '康复理疗', '2026-12-30 15:00-16:00', '康宁院区 1 号楼 101', 'IN_SERVICE', '虚构演示订单', 'T-DEMO-002'),
                (102, 'EC2-20261231-0002', 102, 101, NULL, '血压巡检', '2026-12-31 09:00-10:00', '康宁院区 1 号楼 101', 'PENDING', '虚构演示订单', 'T-DEMO-002')
                """);
        jdbc.update("""
                INSERT IGNORE INTO appointment
                  (id, request_key, elder_user_id, family_user_id, service_type, service_date, time_slot, address, remark, status, tenant_id) VALUES
                (101, 'demo2-key-001', 101, 102, '康复理疗', '2026-12-31', '10:00-11:00', '康宁院区 1 号楼 101', '虚构演示预约', 'BOOKED', 'T-DEMO-002')
                """);
        jdbc.update("""
                INSERT IGNORE INTO care_task
                  (id, order_id, caregiver_user_id, elder_user_id, service_type, due_time, status, service_note, tenant_id) VALUES
                (101, 101, 103, 101, '康复理疗', '2026-12-30 15:00:00', 'ACCEPTED', '待提交服务记录', 'T-DEMO-002')
                """);
    }
}
