package com.eldercare.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.regex.Pattern;

/**
 * 从可选请求头 X-Tenant-Id 解析租户并绑定到当前线程；未传时使用单租户 seed 的 T-DEMO-001。
 * 严格白名单校验，避免 tenant_id 进入 SQL 时产生注入风险；请求结束必须清理 ThreadLocal。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TenantFilter extends OncePerRequestFilter {
    private static final Pattern SAFE_TENANT = Pattern.compile("[A-Za-z0-9_-]{1,32}");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String header = request.getHeader("X-Tenant-Id");
        String tenant = header != null && SAFE_TENANT.matcher(header.trim()).matches()
                ? header.trim() : TenantContext.DEFAULT_TENANT;
        TenantContext.set(tenant);
        try {
            chain.doFilter(request, response);
        } finally {
            TenantContext.clear();
        }
    }
}
