package com.eldercare.security;

import java.util.Set;

/** 已认证主体：租户、账号与角色由服务端凭证解析，绝不接受客户端直接指定。 */
public record Principal(String tenantId, String username, String role, Set<String> permissions,
                        boolean demoAdminToken, String clientIp, Long elderUserId) {
    public Principal(String tenantId, String username, String role, Set<String> permissions,
                     boolean demoAdminToken, String clientIp) {
        this(tenantId, username, role, permissions, demoAdminToken, clientIp, null);
    }

    public boolean hasRole(String... allowed) {
        for (String r : allowed) {
            if (r.equals(role)) return true;
        }
        return false;
    }
}
