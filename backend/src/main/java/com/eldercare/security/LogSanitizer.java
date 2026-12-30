package com.eldercare.security;

import java.util.Map;
import java.util.regex.Pattern;

/** 日志与审计脱敏：对 token、密码、密钥、验证码等敏感片段做掩码。 */
public final class LogSanitizer {
    private static final Pattern BEARER = Pattern.compile("(?i)(Bearer\\s+)[A-Za-z0-9._~+/-]+=*");
    private static final Pattern KV_SECRET = Pattern.compile(
            "(?i)(\"(?:password|passwd|token|accessToken|refreshToken|secret|apiKey|authorization|contactCode|phone|idCard)\"\\s*:\\s*\")[^\"]*(\")");
    private static final Pattern QUERY_SECRET = Pattern.compile(
            "(?i)((?:password|token|secret|api[_-]?key|code)=)[^&\\s]+");

    private LogSanitizer() {}

    public static String mask(String text) {
        if (text == null) return "";
        String out = BEARER.matcher(text).replaceAll("***");
        out = KV_SECRET.matcher(out).replaceAll("$1***$2");
        out = QUERY_SECRET.matcher(out).replaceAll("$1***");
        return out.length() > 480 ? out.substring(0, 480) + "...(truncated)" : out;
    }

    public static String maskHeaders(Map<String, String> headers) {
        StringBuilder sb = new StringBuilder();
        headers.forEach((k, v) -> {
            String lower = k.toLowerCase();
            if (lower.contains("authorization") || lower.contains("token") || lower.contains("secret") || lower.contains("cookie")) {
                sb.append(k).append("=***; ");
            } else {
                sb.append(k).append("=").append(mask(v)).append("; ");
            }
        });
        return sb.toString();
    }
}
