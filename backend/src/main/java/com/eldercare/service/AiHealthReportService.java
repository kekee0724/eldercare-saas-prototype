package com.eldercare.service;

import com.eldercare.config.TenantContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AI 健康报告：服务端先把健康记录聚合为只读统计量（次数/平均/最小/最大/最近值），
 * 只把统计量交给模型组织语言，原始记录、姓名与联系方式不出服务端；
 * 模型输出经数字校验，失败或不可用时降级确定性模板，并标注来源供家属可见。
 */
@Service
public class AiHealthReportService {
    private final JdbcTemplate jdbc;
    private final DeepSeekIntentClient deepSeek;

    public AiHealthReportService(JdbcTemplate jdbc, DeepSeekIntentClient deepSeek) {
        this.jdbc = jdbc;
        this.deepSeek = deepSeek;
    }

    public record AiReport(Long elderUserId, int days, String windowStart, String windowEnd,
                           Map<String, Object> statistics, String reportText,
                           String source, String sourceLabel) {}

    public AiReport report(Long elderUserId, Integer daysParam) {
        int days = daysParam == null ? 7 : Math.min(Math.max(daysParam, 1), 90);
        String tenant = TenantContext.get();
        LocalDateTime latest = jdbc.queryForObject(
                "SELECT MAX(measured_at) FROM health_record WHERE tenant_id=? AND elder_user_id=?",
                LocalDateTime.class, tenant, elderUserId);
        LocalDateTime end = latest == null ? LocalDateTime.now() : latest;
        LocalDateTime start = end.minusDays(days);
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT record_type, systolic, diastolic, heart_rate, glucose_value, spo2, temperature, measured_at "
                        + "FROM health_record WHERE tenant_id=? AND elder_user_id=? AND measured_at>? AND measured_at<=? "
                        + "ORDER BY measured_at ASC",
                tenant, elderUserId, start, end);

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totalRecords", rows.size());
        stats.put("days", days);
        addMetric(stats, rows, "BLOOD_PRESSURE", "bloodPressure", "systolic", "diastolic");
        addMetric(stats, rows, "HEART_RATE", "heartRate", "heart_rate", null);
        addMetric(stats, rows, "BLOOD_GLUCOSE", "bloodGlucose", "glucose_value", null);
        addMetric(stats, rows, "BLOOD_OXYGEN", "bloodOxygen", "spo2", null);
        addMetric(stats, rows, "BODY_TEMPERATURE", "bodyTemperature", "temperature", null);

        String statsText = statisticsText(days, stats);
        DeepSeekIntentClient.DeepSeekResult ai = deepSeek.report(statsText);
        if (ai.ok()) {
            return new AiReport(elderUserId, days, start.toString(), end.toString(), stats, ai.value(),
                    "AI_DEEPSEEK", "来源：AI 根据近 " + days + " 天健康统计量生成，数字已与统计量校验；非医疗诊断");
        }
        return new AiReport(elderUserId, days, start.toString(), end.toString(), stats,
                templateText(days, stats), "TEMPLATE_FALLBACK",
                "来源：系统模板根据近 " + days + " 天健康统计量生成（AI 不可用或数字校验未通过时降级）；非医疗诊断");
    }

    private void addMetric(Map<String, Object> stats, List<Map<String, Object>> rows, String type,
                           String key, String col, String col2) {
        List<Map<String, Object>> mine = rows.stream()
                .filter(r -> type.equals(r.get("record_type")) && r.get(col) != null).toList();
        if (mine.isEmpty()) return;
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("count", mine.size());
        putAgg(m, mine, col, "");
        if (col2 != null) putAgg(m, mine, col2, "Diastolic");
        Map<String, Object> last = mine.get(mine.size() - 1);
        m.put("latest", num(last.get(col)));
        if (col2 != null) m.put("latestDiastolic", num(last.get(col2)));
        m.put("latestAt", String.valueOf(last.get("measured_at")));
        stats.put(key, m);
    }

    private void putAgg(Map<String, Object> m, List<Map<String, Object>> rows, String col, String suffix) {
        List<BigDecimal> vals = rows.stream().filter(r -> r.get(col) != null)
                .map(r -> new BigDecimal(String.valueOf(r.get(col)))).toList();
        if (vals.isEmpty()) return;
        BigDecimal sum = vals.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        String prefix = suffix.isEmpty() ? "" : "diastolic";
        m.put(prefix + (suffix.isEmpty() ? "avg" : "Avg"),
                sum.divide(BigDecimal.valueOf(vals.size()), 1, RoundingMode.HALF_UP));
        m.put(prefix + (suffix.isEmpty() ? "min" : "Min"), vals.stream().min(BigDecimal::compareTo).orElse(null));
        m.put(prefix + (suffix.isEmpty() ? "max" : "Max"), vals.stream().max(BigDecimal::compareTo).orElse(null));
    }

    private Object num(Object v) {
        return v == null ? null : new BigDecimal(String.valueOf(v)).stripTrailingZeros();
    }

    /** 只含统计量的文本：这是唯一交给模型的内容。 */
    static String statisticsText(int days, Map<String, Object> stats) {
        StringBuilder sb = new StringBuilder();
        sb.append("近").append(days).append("天共").append(stats.get("totalRecords")).append("条记录。");
        appendMetric(sb, stats, "bloodPressure", "血压", "mmHg");
        appendMetric(sb, stats, "heartRate", "心率", "次/分");
        appendMetric(sb, stats, "bloodGlucose", "血糖", "mmol/L");
        appendMetric(sb, stats, "bloodOxygen", "血氧", "%");
        appendMetric(sb, stats, "bodyTemperature", "体温", "℃");
        return sb.toString();
    }

    @SuppressWarnings("unchecked")
    private static void appendMetric(StringBuilder sb, Map<String, Object> stats, String key,
                                     String label, String unit) {
        Object v = stats.get(key);
        if (!(v instanceof Map)) return;
        Map<String, Object> m = (Map<String, Object>) v;
        sb.append(label).append(m.get("count")).append("次，平均").append(m.get("avg"));
        if (m.containsKey("diastolicAvg")) sb.append("/").append(m.get("diastolicAvg"));
        sb.append(unit).append("，最近").append(m.get("latest"));
        if (m.containsKey("latestDiastolic")) sb.append("/").append(m.get("latestDiastolic"));
        sb.append(unit).append("。");
    }

    static String templateText(int days, Map<String, Object> stats) {
        if (Integer.valueOf(0).equals(stats.get("totalRecords"))) {
            return "近 " + days + " 天暂无健康记录，暂无法生成小结。";
        }
        return "健康小结（模板）：" + statisticsText(days, stats) + "以上为记录统计，不作医疗判断。";
    }
}
