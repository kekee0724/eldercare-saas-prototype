package com.eldercare.config;

/**
 * 租户上下文：每个请求线程绑定一个 tenant_id，由 TenantFilter 设置并在结束时清理。
 * 演示阶段仅提供单租户 seed（T-DEMO-001），可通过请求头 X-Tenant-Id 切换以验证行级隔离。
 */
public final class TenantContext {
    public static final String DEFAULT_TENANT = "T-DEMO-001";
    private static final ThreadLocal<String> HOLDER = new ThreadLocal<>();

    private TenantContext() {}

    public static void set(String tenantId) {
        HOLDER.set(tenantId == null || tenantId.isBlank() ? DEFAULT_TENANT : tenantId);
    }

    public static String get() {
        String tenant = HOLDER.get();
        return tenant == null || tenant.isBlank() ? DEFAULT_TENANT : tenant;
    }

    public static void clear() {
        HOLDER.remove();
    }
}
