package com.eldercare.security;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.Map;

/** 操作审计落库：非 GET 请求、登录与拒绝事件均记录，敏感字段经脱敏。 */
@Service
public class AuditService {
    private final JdbcTemplate jdbc;

    public AuditService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void record(String tenantId, String actor, String role, String method, String path,
                       Integer httpStatus, String result, String detail, String clientIp) {
        try {
            jdbc.update("INSERT INTO sys_audit_log (tenant_id, actor, role, action, target, http_status, result, detail, client_ip) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    tenantId == null ? "T-DEMO-001" : tenantId,
                    LogSanitizer.mask(actor == null ? "anonymous" : actor),
                    role,
                    method + " " + path,
                    LogSanitizer.mask(path),
                    httpStatus,
                    result,
                    LogSanitizer.mask(detail),
                    clientIp);
        } catch (Exception ex) {
            // 审计写失败不吞掉主业务，但必须告警
            System.err.println("[AUDIT WARN] " + LogSanitizer.mask(ex.getMessage()));
        }
    }

    public java.util.List<Map<String, Object>> list(String tenantId, int limit) {
        return jdbc.queryForList(
                "SELECT id, tenant_id, actor, role, action, http_status, result, detail, client_ip, created_at "
                        + "FROM sys_audit_log WHERE tenant_id = ? ORDER BY id DESC LIMIT ?",
                tenantId, Math.min(Math.max(limit, 1), 200));
    }
}
