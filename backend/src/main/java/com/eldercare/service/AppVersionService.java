package com.eldercare.service;

import com.eldercare.common.BusinessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 四 App 版本公告与历史：公开只读，真实版本来自 app_version 表，与下载页同数据源。 */
@Service
public class AppVersionService {
    private static final Map<String, String> ALIASES = new java.util.LinkedHashMap<>();
    static {
        for (String alias : List.of("anban", "anban-native", "anban-robot")) ALIASES.put(alias, "anban");
        for (String alias : List.of("health", "anban-health", "bp-simulator")) ALIASES.put(alias, "health");
        for (String alias : List.of("service", "anban-service", "anban-family", "uniapp")) ALIASES.put(alias, "service");
        for (String alias : List.of("admin", "anban-guanjia", "anban-admin")) ALIASES.put(alias, "admin");
    }

    private static final String VERSION_REGEX = "\\d+\\.\\d+\\.\\d+";

    private final JdbcTemplate jdbc;

    public AppVersionService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public String canonicalKey(String appKey) {
        String key = ALIASES.get(appKey == null ? "" : appKey.trim().toLowerCase(java.util.Locale.ROOT));
        if (key == null) throw BusinessException.notFound("找不到这个应用版本信息");
        return key;
    }

    /** 分段数值比较：1.10.0 > 1.9.0；非法版本串返回 null。 */
    public static int[] parseVersion(String version) {
        if (version == null || !version.matches(VERSION_REGEX)) return null;
        String[] parts = version.split("\\.");
        try {
            int[] nums = new int[3];
            for (int i = 0; i < 3; i++) nums[i] = Integer.parseInt(parts[i]);
            return nums;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    public static int compare(String left, String right) {
        int[] a = parseVersion(left);
        int[] b = parseVersion(right);
        if (a == null || b == null) throw BusinessException.badRequest("版本号格式不正确，应为 x.y.z");
        for (int i = 0; i < 3; i++) {
            if (a[i] != b[i]) return Integer.compare(a[i], b[i]);
        }
        return 0;
    }

    /**
     * 版本判定统一以 versionCode 数值为准（兼容仅传 versionName 的旧调用方，按分段数值比较）：
     * 当前码 >= 最新码 → hasUpdate=false；低于最新码 → hasUpdate=true；
     * 强制更新仅在低于最低支持版本码（minSupportedVersionCode）时触发，不受 latest.forceUpdate 标志直接影响。
     *
     * 运行环境判定：网页环境（含伪装 UA）一律 hasUpdate=false、forceUpdate=false，
     * 只返回版本公告元数据供下载页展示；仅原生 App / uni-app 打包 App 环境才允许更新判定与弹窗。
     */
    public Map<String, Object> latest(String appKey, String currentVersion) {
        return latest(appKey, currentVersion, null, false);
    }

    public Map<String, Object> latest(String appKey, String currentVersion, Integer currentVersionCode) {
        return latest(appKey, currentVersion, currentVersionCode, false);
    }

    public Map<String, Object> latest(String appKey, String currentVersion,
                                      Integer currentVersionCode, boolean updateEligible) {
        String key = canonicalKey(appKey);
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM app_version WHERE app_key = ? ORDER BY version_code DESC, id DESC", key);
        if (rows.isEmpty()) throw BusinessException.notFound("找不到这个应用版本信息");
        if (currentVersionCode != null && currentVersionCode < 1) {
            throw BusinessException.badRequest("currentVersionCode 必须为正整数");
        }
        if (currentVersion != null && !currentVersion.isBlank() && parseVersion(currentVersion) == null) {
            throw BusinessException.badRequest("版本号格式不正确，应为 x.y.z");
        }
        Map<String, Object> latest = row(rows.get(0));
        String latestVersion = (String) latest.get("latestVersion");
        int latestCode = ((Number) latest.get("versionCode")).intValue();
        int minCode = latest.get("minSupportedVersionCode") instanceof Number n
                ? n.intValue() : Math.max(1, latestCode);
        boolean hasUpdate = false;
        boolean forceUpdate = false;
        if (updateEligible) {
            if (currentVersionCode != null) {
                hasUpdate = currentVersionCode < latestCode;
                forceUpdate = currentVersionCode < minCode;
            } else if (currentVersion != null && !currentVersion.isBlank()) {
                hasUpdate = compare(latestVersion, currentVersion) > 0;
                forceUpdate = compare((String) latest.get("minSupportedVersion"), currentVersion) > 0;
            }
        }
        String runtimeEnv = updateEligible ? "APP" : "WEB";
        latest.put("runtimeEnv", runtimeEnv);
        latest.put("updateEligible", updateEligible);
        latest.put("updatePromptAllowed", updateEligible);
        latest.put("hasUpdate", hasUpdate);
        latest.put("forceUpdate", forceUpdate);
        latest.put("history", history(key));
        return latest;
    }

    public List<Map<String, Object>> history(String appKey) {
        String key = canonicalKey(appKey);
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM app_version WHERE app_key = ? ORDER BY version_code DESC, id DESC", key);
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> row : rows) out.add(row(row));
        return out;
    }

    private Map<String, Object> row(Map<String, Object> r) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("appKey", r.get("app_key"));
        out.put("latestVersion", r.get("version_name"));
        out.put("versionCode", r.get("version_code"));
        out.put("minSupportedVersionCode", r.get("min_supported_version_code"));
        out.put("releaseDate", r.get("release_date"));
        out.put("forceUpdate", ((Number) r.get("force_update")).intValue() == 1);
        out.put("minSupportedVersion", r.get("min_supported_version"));
        out.put("downloadUrl", r.get("download_url"));
        out.put("sha256", r.get("sha256"));
        out.put("fileSize", r.get("file_size"));
        out.put("changelog", r.get("changelog"));
        return out;
    }
}
