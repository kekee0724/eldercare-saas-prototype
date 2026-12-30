package com.eldercare.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/** 零外部依赖 HS256 JWT：仅承载租户、账号、角色与过期时间，密钥只来自环境变量。 */
@Service
public class JwtService {
    private static final Base64.Encoder ENC = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DEC = Base64.getUrlDecoder();

    private final ObjectMapper objectMapper;
    private final byte[] secret;
    private final long accessTtlSeconds;

    public JwtService(ObjectMapper objectMapper,
                      @Value("${app.security.jwt-secret:}") String configuredSecret,
                      @Value("${app.security.access-token-ttl-seconds:900}") long accessTtlSeconds) {
        this.objectMapper = objectMapper;
        this.accessTtlSeconds = accessTtlSeconds;
        if (configuredSecret != null && configuredSecret.length() >= 32) {
            this.secret = configuredSecret.getBytes(StandardCharsets.UTF_8);
        } else {
            byte[] random = new byte[48];
            new SecureRandom().nextBytes(random);
            this.secret = random;
            System.err.println("[SECURITY WARN] JWT_SECRET not configured (>=32 chars); ephemeral key generated, tokens invalidate on restart.");
        }
    }

    public String issueAccessToken(String tenantId, String username, String role) {
        return issueAccessToken(tenantId, username, role, null);
    }

    /** 老人本人身份携带绑定长辈编号 euid，保障多机构切换后 /me、健康、语音与通话归属始终准确。 */
    public String issueAccessToken(String tenantId, String username, String role, Long elderUserId) {
        long now = Instant.now().getEpochSecond();
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("sub", username);
        claims.put("tid", tenantId);
        claims.put("role", role);
        if ("ELDER".equals(role) && elderUserId != null) claims.put("euid", elderUserId);
        claims.put("iat", now);
        claims.put("exp", now + accessTtlSeconds);
        claims.put("jti", sha256(username + ":" + now + ":" + System.nanoTime()).substring(0, 12));
        return sign(claims);
    }

    public JsonNode verify(String token) {
        if (token == null || token.isBlank()) return null;
        String[] parts = token.split("\\.");
        if (parts.length != 3) return null;
        try {
            String signingInput = parts[0] + "." + parts[1];
            byte[] expected = hmac(signingInput.getBytes(StandardCharsets.US_ASCII));
            byte[] actual = DEC.decode(parts[2]);
            if (!MessageDigest.isEqual(expected, actual)) return null;
            JsonNode claims = objectMapper.readTree(DEC.decode(parts[1]));
            long exp = claims.path("exp").asLong(0);
            if (exp <= Instant.now().getEpochSecond()) return null;
            return claims;
        } catch (Exception ex) {
            return null;
        }
    }

    public static String newRefreshToken() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return ENC.encodeToString(bytes);
    }

    public static String sha256(String input) {
        try {
            return ENC.encodeToString(MessageDigest.getInstance("SHA-256")
                    .digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private String sign(Map<String, Object> claims) {
        try {
            String header = ENC.encodeToString(objectMapper.writeValueAsBytes(Map.of("alg", "HS256", "typ", "JWT")));
            String payload = ENC.encodeToString(objectMapper.writeValueAsBytes(claims));
            String input = header + "." + payload;
            String sig = ENC.encodeToString(hmac(input.getBytes(StandardCharsets.US_ASCII)));
            return input + "." + sig;
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private byte[] hmac(byte[] data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return mac.doFinal(data);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
