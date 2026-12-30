package com.eldercare.security;

import com.eldercare.common.ApiResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/** Redis 固定窗口限流：读/写/认证分桶，超限返回 429 与 Retry-After。 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class RateLimitFilter extends OncePerRequestFilter {
    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final long readLimit;
    private final long writeLimit;
    private final long authLimit;
    private final long windowSeconds;

    public RateLimitFilter(StringRedisTemplate redis, ObjectMapper objectMapper,
                           @Value("${app.rate-limit.read-per-minute:120}") long readLimit,
                           @Value("${app.rate-limit.write-per-minute:40}") long writeLimit,
                           @Value("${app.rate-limit.auth-per-minute:12}") long authLimit,
                           @Value("${app.rate-limit.window-seconds:60}") long windowSeconds) {
        this.redis = redis;
        this.objectMapper = objectMapper;
        this.readLimit = readLimit;
        this.writeLimit = writeLimit;
        this.authLimit = authLimit;
        this.windowSeconds = windowSeconds;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        // 后端只绑回环：来自 127.0.0.1 且无 X-Forwarded-For 的请求为内部服务互调（如 IoT 模拟器），
        // 由 Nginx 单入口统一限流，避免内部互调与公网客户端共享同一限流桶。
        String remote = request.getRemoteAddr();
        if (("127.0.0.1".equals(remote) || "::1".equals(remote)) && request.getHeader("X-Forwarded-For") == null) {
            chain.doFilter(request, response);
            return;
        }
        String path = request.getRequestURI();
        String method = request.getMethod();
        String scope;
        long limit;
        if (path.startsWith("/api/auth/") || path.startsWith("/api/platform/")) {
            scope = "auth"; limit = authLimit;
        } else if ("GET".equalsIgnoreCase(method) || "HEAD".equalsIgnoreCase(method) || "OPTIONS".equalsIgnoreCase(method)) {
            scope = "read"; limit = readLimit;
        } else {
            scope = "write"; limit = writeLimit;
        }
        String key = "eldercare:rl:" + scope + ":" + AuthFilter.clientIp(request) + ":" + (System.currentTimeMillis() / (windowSeconds * 1000));
        try {
            Long count = redis.opsForValue().increment(key);
            if (count != null && count == 1L) redis.expire(key, Duration.ofSeconds(windowSeconds + 5));
            if (count != null && count > limit) {
                response.setStatus(429);
                response.setHeader("Retry-After", String.valueOf(windowSeconds));
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                objectMapper.writeValue(response.getWriter(), ApiResponse.fail(429, "请求过于频繁，请稍后重试"));
                return;
            }
        } catch (Exception ex) {
            System.err.println("[RATELIMIT WARN] Redis unavailable: " + LogSanitizer.mask(ex.getMessage()));
        }
        chain.doFilter(request, response);
    }
}
