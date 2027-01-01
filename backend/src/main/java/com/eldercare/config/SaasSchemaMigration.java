package com.eldercare.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 幂等多租户 SaaS 迁移：补齐微信绑定预留字段、公开演示目录表与双演示租户独立业务数据。
 * P0 更名：榕安邻里照护站 / 松和长者颐养中心 / 邻悦居家照护服务社 / 和顺社区照护站；
 * 幂等将既有演示库中的旧机构名与旧老人名更新为新名，不触碰 status / is_demo / 真实租户。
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
        ensureColumn("health_record", "spo2", "SMALLINT DEFAULT NULL COMMENT '血氧饱和度 %'");
        ensureColumn("health_record", "temperature", "DECIMAL(4,1) DEFAULT NULL COMMENT '体温 ℃'");
        ensureColumn("health_record", "glucose_context", "VARCHAR(24) DEFAULT NULL COMMENT 'FASTING/POSTPRANDIAL'");

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS sys_tenant_directory (
                  tenant_id VARCHAR(32) NOT NULL PRIMARY KEY COMMENT '租户标识',
                  tenant_type VARCHAR(32) NOT NULL COMMENT 'COMMUNITY_STATION/CARE_FACILITY/HOME_SERVICE',
                  type_name VARCHAR(64) NOT NULL COMMENT '租户类型名称',
                  display_name VARCHAR(128) NOT NULL COMMENT '公开机构/社区名称',
                  community_label VARCHAR(128) NOT NULL COMMENT '所属社区或机构片区',
                  demo_phone VARCHAR(32) DEFAULT NULL COMMENT '演示手机号',
                  demo_code VARCHAR(16) DEFAULT NULL COMMENT '仅演示租户使用的固定验证码',
                  demo_role VARCHAR(32) DEFAULT NULL COMMENT '演示登录后角色',
                  demo_username VARCHAR(64) DEFAULT NULL COMMENT '演示账号名',
                  public_listed TINYINT NOT NULL DEFAULT 1 COMMENT '1=允许公开只读列表展示',
                  sort_order INT NOT NULL DEFAULT 0,
                  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                  INDEX idx_directory_type (tenant_type, sort_order)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
                """);

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS elder_phone_binding (
                  phone VARCHAR(32) NOT NULL PRIMARY KEY COMMENT '演示预绑定手机号',
                  tenant_id VARCHAR(32) NOT NULL,
                  elder_user_id BIGINT NOT NULL,
                  family_user_id BIGINT DEFAULT NULL,
                  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                  INDEX idx_phone_binding_tenant (tenant_id)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
                """);
        jdbc.update("""
                INSERT IGNORE INTO elder_phone_binding (phone, tenant_id, elder_user_id, family_user_id) VALUES
                  ('13800000001', 'T-DEMO-001', 1, 2)
                """);

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS app_version (
                  id BIGINT AUTO_INCREMENT PRIMARY KEY,
                  app_key VARCHAR(32) NOT NULL,
                  version_name VARCHAR(32) NOT NULL,
                  version_code INT NOT NULL,
                  release_date VARCHAR(16) NOT NULL,
                  force_update TINYINT NOT NULL DEFAULT 0,
                  min_supported_version VARCHAR(32) NOT NULL DEFAULT '0.0.0',
                  download_url VARCHAR(255) NOT NULL,
                  sha256 VARCHAR(64) NOT NULL,
                  file_size BIGINT NOT NULL,
                  changelog VARCHAR(500) NOT NULL,
                  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                  UNIQUE KEY uk_app_version (app_key, version_name),
                  INDEX idx_app_version_key (app_key, version_code)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
                """);

        ensureColumn("sys_tenant_directory", "latitude", "DOUBLE DEFAULT NULL COMMENT '演示机构公开纬度'");
        ensureColumn("sys_tenant_directory", "longitude", "DOUBLE DEFAULT NULL COMMENT '演示机构公开经度'");
        ensureColumn("app_version", "min_supported_version_code",
                "INT NOT NULL DEFAULT 1 COMMENT '最低支持版本码，强制更新唯一依据'");
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS iot_ingest_request (
                  id BIGINT AUTO_INCREMENT PRIMARY KEY,
                  tenant_id VARCHAR(32) NOT NULL DEFAULT 'T-DEMO-001',
                  request_id VARCHAR(128) NOT NULL,
                  payload_digest VARCHAR(64) NOT NULL,
                  device_id VARCHAR(64) NOT NULL,
                  elder_user_id BIGINT NOT NULL,
                  health_record_id BIGINT DEFAULT NULL,
                  status VARCHAR(20) NOT NULL DEFAULT 'ACCEPTED',
                  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                  UNIQUE KEY uk_iot_ingest_tenant_request (tenant_id, request_id),
                  INDEX idx_iot_ingest_device (tenant_id, device_id, created_at DESC)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
                """);
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS iot_exception_ticket (
                  id BIGINT AUTO_INCREMENT PRIMARY KEY,
                  tenant_id VARCHAR(32) NOT NULL DEFAULT 'T-DEMO-001',
                  request_id VARCHAR(128) NOT NULL,
                  device_id VARCHAR(64) NOT NULL,
                  elder_user_id BIGINT NOT NULL,
                  reason VARCHAR(64) NOT NULL,
                  expected_digest VARCHAR(64) NOT NULL,
                  actual_digest VARCHAR(64) NOT NULL,
                  status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
                  resolution VARCHAR(500) DEFAULT NULL,
                  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                  resolved_at DATETIME DEFAULT NULL,
                  UNIQUE KEY uk_iot_ticket_conflict (tenant_id, request_id, actual_digest),
                  INDEX idx_iot_ticket_status (tenant_id, status, created_at DESC)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
                """);
        seedTenants();
        seedDirectory();
        seedAccounts();
        renameExistingDemoRows();
        seedDemoTenantTwoData();
        seedFamilyContacts();
        seedMultiTenantBindingDemo();
        seedAppVersions();
    }

    /**
     * 老人多机构绑定与家属多机构下单：绑定关系为多对多（phone × tenant_id → elder_user_id），
     * 梁秀兰在榕安邻里照护站与松和长者颐养中心各有独立档案、健康、通话与订单任务，默认上次机构为 T-DEMO-001。
     */
    private void seedMultiTenantBindingDemo() {
        jdbc.execute("""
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
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
                """);
        // 从既有单机构绑定表幂等迁移，不破坏已上线演示数据
        jdbc.update("""
                INSERT IGNORE INTO elder_tenant_binding
                  (phone, tenant_id, elder_user_id, family_user_id, last_used_at, sort_order)
                SELECT phone, tenant_id, elder_user_id, family_user_id, CURRENT_TIMESTAMP, 1
                FROM elder_phone_binding
                """);
        jdbc.update("""
                INSERT IGNORE INTO elder_tenant_binding
                  (phone, tenant_id, elder_user_id, family_user_id, last_used_at, sort_order)
                VALUES ('13800000001', 'T-DEMO-002', 106, 107, NULL, 2)
                """);
        // 默认上次机构为 T-DEMO-001（保持主链路血压基线 138/86 不变）
        jdbc.update("""
                UPDATE elder_tenant_binding SET last_used_at = CURRENT_TIMESTAMP
                WHERE phone = '13800000001' AND tenant_id = 'T-DEMO-001' AND last_used_at IS NULL
                """);

        // 第二家机构下梁秀兰的独立演示档案与家属/护工，ID 从 106 起，与 T-DEMO-001 完全隔离
        jdbc.update("""
                INSERT IGNORE INTO sys_user (id, name, role, contact_code, address, remark, tenant_id) VALUES
                  (106, '梁秀兰', 'ELDER', 'DEMO2-E-003', '松和院区 1 号楼 101', '演示数据', 'T-DEMO-002'),
                  (107, '梁志远', 'FAMILY', 'DEMO2-F-003', '松和院区 1 号楼 101', '演示数据', 'T-DEMO-002'),
                  (108, '梁秀英', 'FAMILY', 'DEMO2-F-004', '松和院区 1 号楼 101', '演示数据', 'T-DEMO-002'),
                  (109, '陈素琴', 'CAREGIVER', 'DEMO2-C-002', '松和长者颐养中心', '演示数据', 'T-DEMO-002')
                """);
        jdbc.update("""
                INSERT IGNORE INTO health_record
                  (id, elder_user_id, record_type, systolic, diastolic, heart_rate, glucose_value,
                   spo2, temperature, measured_at, source, tenant_id) VALUES
                  (201, 106, 'BLOOD_PRESSURE', 124, 78, NULL, NULL, NULL, NULL, '2026-12-29 08:30:00', 'DEMO', 'T-DEMO-002'),
                  (202, 106, 'BLOOD_PRESSURE', 122, 76, NULL, NULL, NULL, NULL, '2026-12-30 08:30:00', 'DEMO', 'T-DEMO-002'),
                  (203, 106, 'HEART_RATE', NULL, NULL, 72, NULL, NULL, NULL, '2026-12-30 08:32:00', 'DEMO', 'T-DEMO-002'),
                  (204, 106, 'BLOOD_GLUCOSE', NULL, NULL, NULL, 5.40, NULL, NULL, '2026-12-30 07:40:00', 'DEMO', 'T-DEMO-002'),
                  (205, 106, 'BLOOD_OXYGEN', NULL, NULL, NULL, NULL, 98, NULL, '2026-12-30 08:35:00', 'DEMO', 'T-DEMO-002'),
                  (206, 106, 'BODY_TEMPERATURE', NULL, NULL, NULL, NULL, NULL, 36.5, '2026-12-30 08:36:00', 'DEMO', 'T-DEMO-002')
                """);
        jdbc.update("""
                INSERT IGNORE INTO family_contact
                  (id, elder_user_id, family_user_id, relation, contact_code, demo_tag, sort_order, tenant_id) VALUES
                  (101, 106, 107, '儿子', 'DEMO2-F-003', '演示', 1, 'T-DEMO-002'),
                  (102, 106, 108, '女儿', 'DEMO2-F-004', '演示', 2, 'T-DEMO-002')
                """);
        jdbc.update("""
                INSERT IGNORE INTO family_call_record
                  (id, elder_user_id, family_contact_id, family_user_id, family_name, relation,
                   status, notice, created_at, tenant_id) VALUES
                  (101, 106, 101, 107, '梁志远', '儿子', 'DEMO_PLACEHOLDER',
                   '亲情通话为演示入口占位，RTC 未接通，确认后仅写入演示通话记录，不会真的拨通电话',
                   '2026-12-30 10:00:00', 'T-DEMO-002')
                """);
        jdbc.update("""
                INSERT IGNORE INTO service_order
                  (id, order_no, family_user_id, elder_user_id, caregiver_user_id, service_type,
                   time_slot, address, status, remark, tenant_id) VALUES
                  (201, 'EC2-20261231-0003', 107, 106, 109, '助浴护理',
                   '2026-12-31 14:00-15:00', '松和院区 1 号楼 101', 'ACCEPTED', '演示订单', 'T-DEMO-002')
                """);
        jdbc.update("""
                INSERT IGNORE INTO care_task
                  (id, order_id, caregiver_user_id, elder_user_id, service_type,
                   due_time, status, service_note, tenant_id) VALUES
                  (201, 201, 109, 106, '助浴护理', '2026-12-31 14:00:00', 'ACCEPTED', '待提交服务记录', 'T-DEMO-002')
                """);
    }

    /** 安伴亲情通话：幂等补齐梁秀兰的 3 位演示家属档案与联系人关系（仅演示字段）。 */
    private void seedFamilyContacts() {
        jdbc.execute("""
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
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
                """);
        jdbc.execute("""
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
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
                """);
        jdbc.update("""
                INSERT IGNORE INTO sys_user (id, name, role, contact_code, address, remark, tenant_id) VALUES
                  (8, '梁秀英', 'FAMILY', 'DEMO-F-004', '榕安社区 1 号楼 101', '演示数据', 'T-DEMO-001'),
                  (9, '梁晓梅', 'FAMILY', 'DEMO-F-005', '榕安社区 5 号楼 502', '演示数据', 'T-DEMO-001')
                """);
        jdbc.update("""
                INSERT IGNORE INTO family_contact
                  (id, elder_user_id, family_user_id, relation, contact_code, demo_tag, sort_order, tenant_id) VALUES
                  (1, 1, 2, '儿子', 'DEMO-F-001', '演示', 1, 'T-DEMO-001'),
                  (2, 1, 8, '女儿', 'DEMO-F-004', '演示', 2, 'T-DEMO-001'),
                  (3, 1, 9, '孙女', 'DEMO-F-005', '演示', 3, 'T-DEMO-001')
                """);
    }

    /** 四个 App 的真实发布版本与 APK 指纹（与下载页同数据源，历史版本不编造）。 */
    private void seedAppVersions() {
        try (var in = getClass().getResourceAsStream("/app-versions.json")) {
            if (in == null) return;
            com.fasterxml.jackson.databind.JsonNode root = new com.fasterxml.jackson.databind.ObjectMapper().readTree(in);
            Map<String, List<String>> keep = new LinkedHashMap<>();
            for (com.fasterxml.jackson.databind.JsonNode n : root) {
                jdbc.update("""
                        INSERT INTO app_version
                          (app_key, version_name, version_code, release_date, force_update, min_supported_version,
                           min_supported_version_code, download_url, sha256, file_size, changelog)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        ON DUPLICATE KEY UPDATE
                          version_code = VALUES(version_code), release_date = VALUES(release_date),
                          force_update = VALUES(force_update), min_supported_version = VALUES(min_supported_version),
                          min_supported_version_code = VALUES(min_supported_version_code),
                          download_url = VALUES(download_url), sha256 = VALUES(sha256),
                          file_size = VALUES(file_size), changelog = VALUES(changelog)
                        """,
                        n.path("appKey").asText(), n.path("versionName").asText(), n.path("versionCode").asInt(),
                        n.path("releaseDate").asText(), n.path("forceUpdate").asBoolean() ? 1 : 0,
                        n.path("minSupportedVersion").asText(),
                        n.has("minSupportedVersionCode") ? n.path("minSupportedVersionCode").asInt()
                                : Math.max(1, n.path("versionCode").asInt()),
                        n.path("downloadUrl").asText(), n.path("sha256").asText(),
                        n.path("fileSize").asLong(), n.path("changelog").asText());
                keep.computeIfAbsent(n.path("appKey").asText(), k -> new ArrayList<>())
                        .add(n.path("versionName").asText());
            }
            // 版本表与 app-versions.json 严格同源：清除已失效的历史条目，避免下载页与接口出现哈希不符的旧包
            for (Map.Entry<String, List<String>> entry : keep.entrySet()) {
                String marks = String.join(",", Collections.nCopies(entry.getValue().size(), "?"));
                Object[] args = new Object[entry.getValue().size() + 1];
                args[0] = entry.getKey();
                System.arraycopy(entry.getValue().toArray(), 0, args, 1, entry.getValue().size());
                jdbc.update("DELETE FROM app_version WHERE app_key = ? AND version_name NOT IN (" + marks + ")", args);
            }
        } catch (Exception ex) {
            throw new IllegalStateException("无法读取 app-versions.json", ex);
        }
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
                  ('T-DEMO-002', '松和长者颐养中心演示租户', 'ACTIVE', 1, '演示 Coordinator',
                   'CARE_FACILITY', '松和长者颐养中心', '13800000002', '246810', 'STAFF', 'demo2', 1),
                  ('T-DEMO-003', '邻悦居家照护服务社演示租户', 'ACTIVE', 1, '演示 Coordinator',
                   'HOME_SERVICE', '邻悦居家照护服务社', '13800000003', '246810', 'STAFF', 'demo3', 1),
                  ('T-DEMO-DISABLED', '和顺社区照护站（已停用）', 'DISABLED', 1, '演示 Coordinator',
                   'COMMUNITY_STATION', '和顺社区照护站', '13800000009', '246810', 'STAFF', 'demo_disabled', 1)
                """);
        // 幂等更名：只改演示租户的公开名称与演示联系字段，不触碰 status / is_demo
        jdbc.update("""
                UPDATE sys_tenant SET name='榕安邻里照护站演示租户', tenant_type='COMMUNITY_STATION',
                  display_name='榕安邻里照护站', demo_phone='13800000001', demo_code='246810',
                  demo_role='STAFF', demo_username='demo', public_listed=1
                WHERE tenant_id='T-DEMO-001'
                """);
        jdbc.update("""
                UPDATE sys_tenant SET name='松和长者颐养中心演示租户', tenant_type='CARE_FACILITY',
                  display_name='松和长者颐养中心', demo_phone='13800000002', demo_code='246810',
                  demo_role='STAFF', demo_username='demo2', public_listed=1
                WHERE tenant_id='T-DEMO-002'
                """);
        jdbc.update("""
                UPDATE sys_tenant SET name='邻悦居家照护服务社演示租户', tenant_type='HOME_SERVICE',
                  display_name='邻悦居家照护服务社', demo_phone='13800000003', demo_code='246810',
                  demo_role='STAFF', demo_username='demo3', public_listed=1
                WHERE tenant_id='T-DEMO-003'
                """);
        jdbc.update("""
                UPDATE sys_tenant SET name='和顺社区照护站（已停用）', tenant_type='COMMUNITY_STATION',
                  display_name='和顺社区照护站', demo_phone='13800000009', demo_code='246810',
                  demo_role='STAFF', demo_username='demo_disabled', public_listed=1
                WHERE tenant_id='T-DEMO-DISABLED'
                """);
    }

    private void seedDirectory() {
        jdbc.update("""
                INSERT IGNORE INTO sys_tenant_directory
                  (tenant_id, tenant_type, type_name, display_name, community_label,
                   demo_phone, demo_code, demo_role, demo_username, public_listed, sort_order)
                VALUES
                  ('T-DEMO-001', 'COMMUNITY_STATION', '社区养老站', '榕安邻里照护站', '榕安社区',
                   '13800000001', '246810', 'STAFF', 'demo', 1, 1),
                  ('T-DEMO-002', 'CARE_FACILITY', '养老机构', '松和长者颐养中心', '松和院区',
                   '13800000002', '246810', 'STAFF', 'demo2', 1, 2),
                  ('T-DEMO-003', 'HOME_SERVICE', '居家服务商', '邻悦居家照护服务社', '邻悦服务片区',
                   '13800000003', '246810', 'STAFF', 'demo3', 1, 3),
                  ('T-DEMO-DISABLED', 'COMMUNITY_STATION', '社区养老站', '和顺社区照护站', '和顺社区',
                   '13800000009', '246810', 'STAFF', 'demo_disabled', 1, 4)
                """);
        jdbc.update("""
                UPDATE sys_tenant_directory SET type_name='社区养老站', display_name='榕安邻里照护站',
                  community_label='榕安社区' WHERE tenant_id='T-DEMO-001'
                """);
        jdbc.update("""
                UPDATE sys_tenant_directory SET type_name='养老机构', display_name='松和长者颐养中心',
                  community_label='松和院区' WHERE tenant_id='T-DEMO-002'
                """);
        jdbc.update("""
                UPDATE sys_tenant_directory SET type_name='居家服务商', display_name='邻悦居家照护服务社',
                  community_label='邻悦服务片区' WHERE tenant_id='T-DEMO-003'
                """);
        jdbc.update("""
                UPDATE sys_tenant_directory SET type_name='社区养老站', display_name='和顺社区照护站',
                  community_label='和顺社区' WHERE tenant_id='T-DEMO-DISABLED'
                """);
        // 演示机构公开坐标，仅用于距离排序展示；非真实机构地址
        jdbc.update("UPDATE sys_tenant_directory SET latitude=30.2755, longitude=120.1570 WHERE tenant_id='T-DEMO-001'");
        jdbc.update("UPDATE sys_tenant_directory SET latitude=30.2890, longitude=120.1720 WHERE tenant_id='T-DEMO-002'");
        jdbc.update("UPDATE sys_tenant_directory SET latitude=30.2600, longitude=120.1480 WHERE tenant_id='T-DEMO-003'");
        jdbc.update("UPDATE sys_tenant_directory SET latitude=30.2810, longitude=120.1600 WHERE tenant_id='T-DEMO-DISABLED'");
    }

    private void seedAccounts() {
        jdbc.update("UPDATE sys_account SET phone='13800000001' WHERE tenant_id='T-DEMO-001' AND username='demo' AND phone IS NULL");
        jdbc.update("""
                INSERT IGNORE INTO sys_account (tenant_id, username, password_hash, role, status, display_name, phone)
                VALUES
                  ('T-DEMO-002', 'demo2', ?, 'STAFF', 'ACTIVE', '松和演示业务账号', '13800000002'),
                  ('T-DEMO-003', 'demo3', ?, 'STAFF', 'ACTIVE', '邻悦演示业务账号', '13800000003'),
                  ('T-DEMO-DISABLED', 'demo_disabled', ?, 'STAFF', 'DISABLED', '和顺演示业务账号', '13800000009')
                """, DEMO_PASSWORD_HASH, DEMO_PASSWORD_HASH, DEMO_PASSWORD_HASH);
        jdbc.update("UPDATE sys_account SET display_name='松和演示业务账号' WHERE tenant_id='T-DEMO-002' AND username='demo2'");
        jdbc.update("UPDATE sys_account SET display_name='邻悦演示业务账号' WHERE tenant_id='T-DEMO-003' AND username='demo3'");
        jdbc.update("UPDATE sys_account SET display_name='和顺演示业务账号' WHERE tenant_id='T-DEMO-DISABLED' AND username='demo_disabled'");
    }

    /** 幂等迁移线上既有演示库：旧机构名/旧老人名一次性换成新名，真实租户绝不被触碰。 */
    private void renameExistingDemoRows() {
        Map<String, String> oneNames = Map.of(
                "演示老人甲", "梁秀兰", "演示家属乙", "梁志远", "演示护理员丙", "陈素琴",
                "演示老人丁", "郑瑞昌", "演示家属戊", "郑海燕");
        oneNames.forEach((oldName, newName) ->
                jdbc.update("UPDATE sys_user SET name=? WHERE tenant_id='T-DEMO-001' AND name=?", newName, oldName));
        jdbc.update("UPDATE sys_user SET name='邱国安', address='榕安社区 3 号楼 301' WHERE tenant_id='T-DEMO-001' AND id=6");
        jdbc.update("UPDATE sys_user SET name='邱文静', address='榕安社区 3 号楼 301' WHERE tenant_id='T-DEMO-001' AND id=7");

        Map<String, String> twoNames = Map.of(
                "康宁演示老人甲", "顾秋兰", "康宁演示家属乙", "顾明轩",
                "康宁演示护理员丙", "林晓燕", "康宁演示老人丁", "许玉琴");
        twoNames.forEach((oldName, newName) ->
                jdbc.update("UPDATE sys_user SET name=? WHERE tenant_id='T-DEMO-002' AND name=?", newName, oldName));
        jdbc.update("UPDATE sys_user SET name='许建平', address='松和院区 2 号楼 202' WHERE tenant_id='T-DEMO-002' AND id=105");

        for (String table : List.of("sys_user", "service_order", "appointment")) {
            jdbc.update("UPDATE " + table + " SET address=REPLACE(REPLACE(address, "
                    + "'演示小区 1 号楼 101', '榕安社区 1 号楼 101'), "
                    + "'演示小区 2 号楼 202', '榕安社区 2 号楼 202') WHERE tenant_id='T-DEMO-001'");
            jdbc.update("UPDATE " + table + " SET address=REPLACE(address, "
                    + "'演示服务站 A', '榕安邻里照护站') WHERE tenant_id='T-DEMO-001'");
            jdbc.update("UPDATE " + table + " SET address=REPLACE(address, "
                    + "'康宁院区 1 号楼 101', '松和院区 1 号楼 101') WHERE tenant_id='T-DEMO-002'");
        }
    }

    /** 第二个演示租户的独立演示业务数据；ID 从 101 起，与 T-DEMO-001 完全隔离。 */
    private void seedDemoTenantTwoData() {
        Map<String, Object> row = jdbc.queryForMap("SELECT COUNT(*) AS c FROM sys_user WHERE tenant_id='T-DEMO-002'");
        if (((Number) row.get("c")).intValue() > 0) return;

        jdbc.update("""
                INSERT IGNORE INTO sys_user (id, name, role, contact_code, address, remark, tenant_id) VALUES
                (101, '顾秋兰', 'ELDER', 'DEMO2-E-001', '松和院区 1 号楼 101', '演示数据', 'T-DEMO-002'),
                (102, '顾明轩', 'FAMILY', 'DEMO2-F-001', '松和院区 1 号楼 101', '演示数据', 'T-DEMO-002'),
                (103, '林晓燕', 'CAREGIVER', 'DEMO2-C-001', '松和长者颐养中心', '演示数据', 'T-DEMO-002'),
                (104, '许玉琴', 'ELDER', 'DEMO2-E-002', '松和院区 2 号楼 202', '演示数据', 'T-DEMO-002'),
                (105, '许建平', 'FAMILY', 'DEMO2-F-002', '松和院区 2 号楼 202', '演示数据', 'T-DEMO-002')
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
                (101, 'EC2-20261230-0001', 102, 101, 103, '康复理疗', '2026-12-30 15:00-16:00', '松和院区 1 号楼 101', 'IN_SERVICE', '演示订单', 'T-DEMO-002'),
                (102, 'EC2-20261231-0002', 102, 101, NULL, '血压巡检', '2026-12-31 09:00-10:00', '松和院区 1 号楼 101', 'PENDING', '演示订单', 'T-DEMO-002')
                """);
        jdbc.update("""
                INSERT IGNORE INTO appointment
                  (id, request_key, elder_user_id, family_user_id, service_type, service_date, time_slot, address, remark, status, tenant_id) VALUES
                (101, 'demo2-key-001', 101, 102, '康复理疗', '2026-12-31', '10:00-11:00', '松和院区 1 号楼 101', '演示预约', 'BOOKED', 'T-DEMO-002')
                """);
        jdbc.update("""
                INSERT IGNORE INTO care_task
                  (id, order_id, caregiver_user_id, elder_user_id, service_type, due_time, status, service_note, tenant_id) VALUES
                (101, 101, 103, 101, '康复理疗', '2026-12-30 15:00:00', 'ACCEPTED', '待提交服务记录', 'T-DEMO-002')
                """);
    }
}
