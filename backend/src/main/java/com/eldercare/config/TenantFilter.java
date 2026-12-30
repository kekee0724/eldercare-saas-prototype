package com.eldercare.config;

import com.eldercare.security.SecurityContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 将 AuthFilter 已解析的可信租户绑定到 TenantContext，供 MyBatis-Plus 行级拦截器使用。
 * 不再读取客户端 X-Tenant-Id 作为身份来源，杜绝请求头伪造越权。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 30)
public class TenantFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        var principal = SecurityContext.get();
        TenantContext.set(principal != null ? principal.tenantId() : TenantContext.DEFAULT_TENANT);
        try {
            chain.doFilter(request, response);
        } finally {
            TenantContext.clear();
        }
    }
}
