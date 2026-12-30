package com.eldercare.security;

/** 当前请求认证上下文，Filter 入口设置并在 finally 清理。 */
public final class SecurityContext {
    private static final ThreadLocal<Principal> HOLDER = new ThreadLocal<>();

    private SecurityContext() {}

    public static void set(Principal principal) {
        HOLDER.set(principal);
    }

    public static Principal get() {
        return HOLDER.get();
    }

    public static void clear() {
        HOLDER.remove();
    }
}
