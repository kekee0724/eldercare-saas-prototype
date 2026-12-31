package com.eldercare.service;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.Set;

/**
 * 版本更新弹窗的运行环境判定：网页环境一律不允许弹 App 更新，只有原生 App 与 uni-app 打包 App 才允许。
 *
 * 判定采用多重信号：客户端环境头 + 平台白名单 + 原生桥接白名单 + 原生壳协议凭证。
 * User-Agent 只是弱信号，不能单独授权；网页伪装 UA 仍判定为 WEB。
 * 协议凭证用于环境区分，不是用户身份认证凭据，不写日志、不输出到响应与证据文本。
 */
@Service
public class RuntimeEnvironmentService {
    public static final String WEB = "WEB";
    public static final String APP = "APP";

    public static final String HEADER_ENV = "X-Client-Env";
    public static final String HEADER_PLATFORM = "X-Client-Platform";
    public static final String HEADER_BRIDGE = "X-Native-Bridge";
    public static final String HEADER_PROOF = "X-Native-Proof";

    public static final String BRIDGE_ANDROID_NATIVE = "ElderCareAndroidNative";
    public static final String BRIDGE_UNIAPP_SHELL = "ElderCareUniAppShell";

    private static final Set<String> PLATFORMS = Set.of("android", "ios");
    private static final Set<String> BRIDGES = Set.of(BRIDGE_ANDROID_NATIVE, BRIDGE_UNIAPP_SHELL);
    private static final String DEFAULT_SHELL_PROOF = "eldercare-native-shell-proof-20261231";

    private final String shellProof;

    public RuntimeEnvironmentService(
            @Value("${APP_SHELL_PROOF:" + DEFAULT_SHELL_PROOF + "}") String shellProof) {
        this.shellProof = shellProof;
    }

    public boolean isAppRequest(HttpServletRequest request) {
        if (request == null) return false;
        String env = header(request, HEADER_ENV);
        String platform = header(request, HEADER_PLATFORM);
        String bridge = header(request, HEADER_BRIDGE);
        String proof = header(request, HEADER_PROOF);
        if (!"APP".equalsIgnoreCase(env)) return false;
        if (platform == null || !PLATFORMS.contains(platform.toLowerCase(Locale.ROOT))) return false;
        if (bridge == null || !BRIDGES.contains(bridge)) return false;
        if (proof == null || !MessageDigest.isEqual(
                proof.getBytes(StandardCharsets.UTF_8), shellProof.getBytes(StandardCharsets.UTF_8))) return false;
        return true;
    }

    public String runtimeEnv(HttpServletRequest request) {
        return isAppRequest(request) ? APP : WEB;
    }

    private static String header(HttpServletRequest request, String name) {
        String value = request.getHeader(name);
        return value == null || value.isBlank() ? null : value.trim();
    }
}
