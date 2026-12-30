package com.eldercare.service;

import com.eldercare.common.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 手机号验证码服务：验证码真实写入 Redis，带过期时间、按手机号限流与错码次数限制。
 * 演示边界：演示机构使用固定演示码并由发码接口显式返回；生产短信服务商未接入。
 */
@Service
public class SmsCodeService {
    public static final String TENANT_DISABLED_MESSAGE = "这个服务站暂时停止服务了，请联系社区工作人员";
    /** 手机号级验证码命名空间：先验证手机号，再选择机构，发码阶段不依赖任何机构。 */
    public static final String PHONE_SCOPE = "PHONE";
    private static final String CODE_PREFIX = "eldercare:sms:code:";
    private static final String RATE_PREFIX = "eldercare:sms:rate:";
    private static final int MAX_SEND_PER_WINDOW = 3;
    private static final int MAX_WRONG_ATTEMPTS = 5;
    private static final long CODE_TTL_SECONDS = 300;
    private static final long RATE_WINDOW_SECONDS = 60;

    private final JdbcTemplate jdbc;
    private final StringRedisTemplate redis;
    private final String demoCode;

    public SmsCodeService(JdbcTemplate jdbc, StringRedisTemplate redis,
                          @Value("${app.sms.demo-code:246810}") String demoCode) {
        this.jdbc = jdbc;
        this.redis = redis;
        this.demoCode = demoCode;
    }

    /** 先手机号后机构的统一发码：仅凭手机号发码，不暴露或要求任何机构信息。 */
    public Map<String, Object> sendCodeForPhone(String phone) {
        if (phone == null || !phone.matches("1[3-9]\\d{9}")) {
            throw new BusinessException(400, "请输入正确的 11 位手机号码");
        }
        String rateKey = RATE_PREFIX + PHONE_SCOPE + ":" + phone;
        Long count = redis.opsForValue().increment(rateKey);
        if (count != null && count == 1L) redis.expire(rateKey, Duration.ofSeconds(RATE_WINDOW_SECONDS));
        if (count != null && count > MAX_SEND_PER_WINDOW) {
            throw new BusinessException(429, "获取验证码太频繁，请稍后再试");
        }
        redis.opsForValue().set(codeKey(PHONE_SCOPE, phone), demoCode + "|0", Duration.ofSeconds(CODE_TTL_SECONDS));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("scope", PHONE_SCOPE);
        result.put("phoneVerifiedStep", "PHONE_CODE_FIRST");
        result.put("maskedPhone", phone.substring(0, 3) + "****" + phone.substring(7));
        result.put("demo", true);
        result.put("demoCode", demoCode);
        result.put("expiresIn", CODE_TTL_SECONDS);
        result.put("smsProvider", "DEMO_FIXED_CODE");
        result.put("demoHint", "演示验证码固定为 " + demoCode + "；请先完成手机号验证，再选择机构。验证码已存 Redis 并校验过期与次数");
        result.put("productionBoundary", "生产环境须接入短信服务商下发真实验证码，当前未接通任何短信通道");
        return result;
    }

    public Map<String, Object> sendCode(String tenantId, String phone) {
        Map<String, Object> dir = requirePublicDemoTenant(tenantId);
        if (phone == null || !phone.matches("1[3-9]\\d{9}")) {
            throw new BusinessException(400, "请输入正确的 11 位手机号码");
        }
        String rateKey = RATE_PREFIX + tenantId + ":" + phone;
        Long count = redis.opsForValue().increment(rateKey);
        if (count != null && count == 1L) redis.expire(rateKey, Duration.ofSeconds(RATE_WINDOW_SECONDS));
        if (count != null && count > MAX_SEND_PER_WINDOW) {
            throw new BusinessException(429, "获取验证码太频繁，请稍后再试");
        }

        redis.opsForValue().set(codeKey(tenantId, phone), demoCode + "|0", Duration.ofSeconds(CODE_TTL_SECONDS));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("tenantId", tenantId);
        result.put("displayName", dir.get("display_name"));
        result.put("maskedPhone", phone.substring(0, 3) + "****" + phone.substring(7));
        result.put("demo", true);
        result.put("demoCode", demoCode);
        result.put("expiresIn", CODE_TTL_SECONDS);
        result.put("smsProvider", "DEMO_FIXED_CODE");
        result.put("demoHint", "演示验证码固定为 " + demoCode + "，仅演示机构可用；验证码已存 Redis 并校验过期与次数");
        result.put("productionBoundary", "生产环境须接入短信服务商下发真实验证码，当前未接通任何短信通道");
        return result;
    }

    /** 手机号级验证码校验：用于「先手机号+验证码完成身份验证」阶段，不依赖机构。 */
    public void verifyCodeForPhone(String phone, String code) {
        if (phone == null || !phone.matches("1[3-9]\\d{9}")) {
            throw new BusinessException(400, "请输入正确的 11 位手机号码");
        }
        verifyCodeInScope(PHONE_SCOPE, phone, code);
    }

    /** 正确返回；错码/过期/超次抛 BusinessException，由全局异常处理器返回真实状态码。 */
    public void verifyCode(String tenantId, String phone, String code) {
        requirePublicDemoTenant(tenantId);
        verifyCodeInScope(tenantId, phone, code);
    }

    private void verifyCodeInScope(String scope, String phone, String code) {
        String key = codeKey(scope, phone);
        String stored = redis.opsForValue().get(key);
        if (stored == null) {
            throw new BusinessException(400, "验证码已过期或尚未获取，请重新获取验证码");
        }
        String[] parts = stored.split("\\|", -1);
        String expected = parts.length > 0 ? parts[0] : "";
        int attempts = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
        if (code == null || !expected.equals(code.trim())) {
            int next = attempts + 1;
            if (next >= MAX_WRONG_ATTEMPTS) {
                redis.delete(key);
                throw new BusinessException(429, "验证码输错次数太多，请重新获取验证码");
            }
            redis.opsForValue().set(key, expected + "|" + next, Duration.ofSeconds(CODE_TTL_SECONDS));
            throw new BusinessException(400, "验证码不对，请重新输入");
        }
        redis.delete(key);
    }

    public Map<String, Object> requirePublicDemoTenant(String tenantId) {
        if (tenantId == null || !tenantId.matches("[A-Za-z0-9_-]{1,32}")) {
            throw BusinessException.notFound("找不到这个机构，请重新选择");
        }
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT d.tenant_id, d.tenant_type, d.type_name, d.display_name, d.community_label,
                       d.demo_phone, d.demo_code, d.demo_role, d.demo_username, d.public_listed,
                       t.status, t.is_demo
                FROM sys_tenant_directory d
                JOIN sys_tenant t ON t.tenant_id = d.tenant_id
                WHERE d.tenant_id = ? AND d.public_listed = 1
                """, tenantId);
        if (rows.isEmpty()) throw BusinessException.notFound("找不到这个机构，请重新选择");
        Map<String, Object> row = rows.get(0);
        if (!"ACTIVE".equals(row.get("status"))) {
            throw new BusinessException(403, TENANT_DISABLED_MESSAGE);
        }
        if (row.get("is_demo") == null || ((Number) row.get("is_demo")).intValue() != 1) {
            throw new BusinessException(403, "生产短信服务商尚未接入，当前仅演示机构支持验证码登录");
        }
        return row;
    }

    public static String codeKey(String tenantId, String phone) {
        return CODE_PREFIX + tenantId + ":" + phone;
    }

    public static String rateKey(String tenantId, String phone) {
        return RATE_PREFIX + tenantId + ":" + phone;
    }
}
