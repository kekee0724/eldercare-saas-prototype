package com.eldercare.service;

import com.eldercare.common.BusinessException;
import com.eldercare.config.TenantContext;
import com.eldercare.dto.RequestDtos;
import com.eldercare.security.AuthService;
import com.eldercare.security.Principal;
import com.eldercare.security.SecurityContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 安伴亲情通话演示服务：从 MySQL 读取绑定长辈的多位演示家属（姓名 + 关系 + 演示胶囊），
 * 防误触确认后把演示通话记录落库；RTC 未接通，绝不伪造真实通话或联系方式。
 */
@Service
public class FamilyCallService {
    public static final String DEMO_NOTICE =
            "亲情通话为演示入口占位，RTC 未接通，确认后仅写入演示通话记录，不会真的拨通电话";
    private static final String STATUS_DEMO_PLACEHOLDER = "DEMO_PLACEHOLDER";
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final JdbcTemplate jdbc;
    private final AuthService authService;

    public FamilyCallService(JdbcTemplate jdbc, AuthService authService) {
        this.jdbc = jdbc;
        this.authService = authService;
    }

    /** 老人本人身份强制解析为绑定长辈，忽略客户端传入的其他老人编号；其他角色沿用请求编号并受租户隔离。 */
    public Long resolveElderId(Long requested) {
        Principal principal = SecurityContext.get();
        if (principal != null && "ELDER".equals(principal.role())) {
            Object bound = authService.elderProfileFor(principal.tenantId()).get("elderUserId");
            if (bound != null) return ((Number) bound).longValue();
        }
        return requested;
    }

    public Map<String, Object> contacts(Long requestedElderId) {
        String tenantId = TenantContext.get();
        Long elderId = resolveElderId(requestedElderId);
        if (elderId == null) throw BusinessException.badRequest("缺少老人编号");
        List<Map<String, Object>> elders = jdbc.queryForList(
                "SELECT id, name FROM sys_user WHERE tenant_id = ? AND id = ? AND role = 'ELDER'",
                tenantId, elderId);
        if (elders.isEmpty()) throw BusinessException.notFound("老人档案不存在");

        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT c.id, c.family_user_id, u.name, c.relation, c.contact_code, c.demo_tag, c.sort_order
                FROM family_contact c
                JOIN sys_user u ON u.id = c.family_user_id AND u.tenant_id = c.tenant_id AND u.role = 'FAMILY'
                WHERE c.tenant_id = ? AND c.elder_user_id = ?
                ORDER BY c.sort_order, c.id
                """, tenantId, elderId);
        List<Map<String, Object>> items = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", row.get("id"));
            item.put("familyUserId", row.get("family_user_id"));
            item.put("name", row.get("name"));
            item.put("relation", row.get("relation"));
            item.put("demoTag", row.get("demo_tag"));
            item.put("contactCode", row.get("contact_code"));
            item.put("sortOrder", row.get("sort_order"));
            items.add(item);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("elderUserId", elderId);
        data.put("elderName", elders.get(0).get("name"));
        data.put("demo", true);
        data.put("rtcConnected", false);
        data.put("publicFieldsOnly", true);
        data.put("notice", DEMO_NOTICE);
        data.put("items", items);
        return data;
    }

    @Transactional
    public Map<String, Object> placeDemoCall(RequestDtos.FamilyCallCreate req) {
        String tenantId = TenantContext.get();
        Long elderId = resolveElderId(req.elderUserId());
        if (elderId == null) throw BusinessException.badRequest("缺少老人编号");
        List<Map<String, Object>> matches = jdbc.queryForList("""
                SELECT c.id, c.family_user_id, u.name, c.relation
                FROM family_contact c
                JOIN sys_user u ON u.id = c.family_user_id AND u.tenant_id = c.tenant_id AND u.role = 'FAMILY'
                WHERE c.tenant_id = ? AND c.elder_user_id = ? AND c.id = ?
                """, tenantId, elderId, req.contactId());
        if (matches.isEmpty()) throw BusinessException.notFound("未找到该老人的演示家属联系人");
        Map<String, Object> contact = matches.get(0);
        long contactId = ((Number) contact.get("id")).longValue();
        long familyUserId = ((Number) contact.get("family_user_id")).longValue();
        String familyName = (String) contact.get("name");
        String relation = (String) contact.get("relation");

        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement("""
                    INSERT INTO family_call_record
                      (elder_user_id, family_contact_id, family_user_id, family_name, relation, status, notice, tenant_id)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """, Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, elderId);
            ps.setLong(2, contactId);
            ps.setLong(3, familyUserId);
            ps.setString(4, familyName);
            ps.setString(5, relation);
            ps.setString(6, STATUS_DEMO_PLACEHOLDER);
            ps.setString(7, DEMO_NOTICE);
            ps.setString(8, tenantId);
            return ps;
        }, keyHolder);
        Number generated = keyHolder.getKey();
        long recordId = generated == null ? 0L : generated.longValue();
        String createdAt = TIME_FMT.format(new Timestamp(System.currentTimeMillis()).toLocalDateTime());

        Map<String, Object> record = new LinkedHashMap<>();
        record.put("id", recordId);
        record.put("elderUserId", elderId);
        record.put("familyContactId", contactId);
        record.put("familyUserId", familyUserId);
        record.put("familyName", familyName);
        record.put("relation", relation);
        record.put("status", STATUS_DEMO_PLACEHOLDER);
        record.put("notice", DEMO_NOTICE);
        record.put("createdAt", createdAt);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("connected", false);
        data.put("rtcConnected", false);
        data.put("notice", DEMO_NOTICE);
        data.put("record", record);
        return data;
    }

    public Map<String, Object> callRecords(Long requestedElderId, int limit) {
        String tenantId = TenantContext.get();
        Long elderId = resolveElderId(requestedElderId);
        if (elderId == null) throw BusinessException.badRequest("缺少老人编号");
        int safeLimit = Math.max(1, Math.min(50, limit));
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT r.id, r.elder_user_id, r.family_contact_id, r.family_user_id, r.family_name,
                       r.relation, r.status, r.notice, r.created_at
                FROM family_call_record r
                WHERE r.tenant_id = ? AND r.elder_user_id = ?
                ORDER BY r.id DESC LIMIT ?
                """, tenantId, elderId, safeLimit);
        List<Map<String, Object>> items = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", row.get("id"));
            item.put("elderUserId", row.get("elder_user_id"));
            item.put("familyContactId", row.get("family_contact_id"));
            item.put("familyUserId", row.get("family_user_id"));
            item.put("familyName", row.get("family_name"));
            item.put("relation", row.get("relation"));
            item.put("status", row.get("status"));
            item.put("notice", row.get("notice"));
            Object createdAt = row.get("created_at");
            item.put("createdAt", createdAt instanceof Timestamp ts
                    ? TIME_FMT.format(ts.toLocalDateTime()) : String.valueOf(createdAt));
            items.add(item);
        }
        Integer total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM family_call_record WHERE tenant_id = ? AND elder_user_id = ?",
                Integer.class, tenantId, elderId);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("elderUserId", elderId);
        data.put("rtcConnected", false);
        data.put("notice", DEMO_NOTICE);
        data.put("total", total == null ? 0 : total);
        data.put("items", items);
        return data;
    }
}
