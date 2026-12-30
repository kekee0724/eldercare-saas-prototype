package com.eldercare.service;

import com.eldercare.entity.HealthRecord;
import com.eldercare.service.DeepSeekIntentClient.DeepSeekResult;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DeepSeekLiveContractTest {

    private HealthRecord bpRecord() {
        HealthRecord bp = new HealthRecord();
        bp.setSystolic(138);
        bp.setDiastolic(86);
        bp.setMeasuredAt(LocalDateTime.of(2026, 12, 30, 8, 30));
        return bp;
    }

    private VoiceIntentService service(DeepSeekIntentClient client, HealthService healthService) {
        return new VoiceIntentService(healthService, mock(AppointmentService.class),
                mock(OrderService.class), client);
    }

    @Test
    void numberGuardRejectsAnyFabricatedValue() {
        String facts = "数据库事实：最近一次血压为 138 比 86 毫米汞柱，测量时间 2026年12月30日 08:30。";
        assertThat(DeepSeekIntentClient.numbersGrounded("您最近一次血压是 138 比 86 毫米汞柱。", facts)).isTrue();
        assertThat(DeepSeekIntentClient.numbersGrounded("您上次测的是 138/86，时间是 2026年12月30日 8:30。", facts)).isTrue();
        assertThat(DeepSeekIntentClient.numbersGrounded("您最近一次血压是 140 比 86 毫米汞柱。", facts)).isFalse();
        assertThat(DeepSeekIntentClient.numbersGrounded("您最近一次血压是 138 比 86，心率 72 次。", facts)).isFalse();
    }

    @Test
    @SuppressWarnings("unchecked")
    void autoModeUsesDeepSeekForIntentAndAnswerWithDatabaseFacts() {
        HealthService healthService = mock(HealthService.class);
        when(healthService.latestBloodPressure(1L)).thenReturn(bpRecord());
        DeepSeekIntentClient client = mock(DeepSeekIntentClient.class);
        when(client.classify("上次血压")).thenReturn(DeepSeekResult.success("LATEST_BLOOD_PRESSURE", "deepseek-flash", 120L));
        when(client.compose(eq("上次血压"), eq("LATEST_BLOOD_PRESSURE"), anyString()))
                .thenReturn(DeepSeekResult.success("您最近一次血压为 138 比 86 毫米汞柱，测量时间是 2026年12月30日 08:30。",
                        "deepseek-flash", 310L));

        VoiceIntentService.VoiceQueryResponse res = service(client, healthService).query("上次血压", 1L, "auto");

        assertThat(res.intent()).isEqualTo("LATEST_BLOOD_PRESSURE");
        assertThat(res.engine()).isEqualTo("deepseek-intent-and-answer");
        assertThat(res.answer()).contains("138 比 86");
        assertThat(res.disclaimer()).contains("DeepSeek 负责意图理解与回答组织")
                .contains("数值来自数据库真实演示记录");
        assertThat(res.aiMeta()).containsEntry("provider", "DeepSeek")
                .containsEntry("status", "ok").containsEntry("fallback", false);
        Map<String, Object> intentMeta = (Map<String, Object>) res.aiMeta().get("intent");
        assertThat(intentMeta).containsEntry("model", "deepseek-flash").containsEntry("elapsedMs", 120L);
        Map<String, Object> answerMeta = (Map<String, Object>) res.aiMeta().get("answer");
        assertThat(answerMeta).containsEntry("status", "ok").containsEntry("elapsedMs", 310L);
    }

    @Test
    @SuppressWarnings("unchecked")
    void answerGuardFailureFallsBackToRuleTemplate() {
        HealthService healthService = mock(HealthService.class);
        when(healthService.latestBloodPressure(1L)).thenReturn(bpRecord());
        DeepSeekIntentClient client = mock(DeepSeekIntentClient.class);
        when(client.classify("上次血压")).thenReturn(DeepSeekResult.success("LATEST_BLOOD_PRESSURE", "deepseek-flash", 90L));
        when(client.compose(anyString(), eq("LATEST_BLOOD_PRESSURE"), anyString()))
                .thenReturn(DeepSeekResult.failure("numeric_guard_rejected", "deepseek-flash", 180L));

        VoiceIntentService.VoiceQueryResponse res = service(client, healthService).query("上次血压", 1L, "auto");

        assertThat(res.engine()).isEqualTo("rule-keywords-prototype");
        assertThat(res.answer()).contains("138 比 86");
        assertThat(res.disclaimer()).contains("基于规则与关键词解析");
        assertThat(res.aiMeta()).containsEntry("provider", "rule-fallback")
                .containsEntry("status", "deepseek_answer_failed").containsEntry("fallback", true);
        Map<String, Object> answerMeta = (Map<String, Object>) res.aiMeta().get("answer");
        assertThat(answerMeta).containsEntry("status", "numeric_guard_rejected");
    }

    @Test
    void ruleModeNeverCallsDeepSeek() {
        HealthService healthService = mock(HealthService.class);
        when(healthService.latestBloodPressure(1L)).thenReturn(bpRecord());
        DeepSeekIntentClient client = mock(DeepSeekIntentClient.class);

        VoiceIntentService.VoiceQueryResponse res = service(client, healthService)
                .query("帮我查一下上次量的血压", 1L, "rule");

        assertThat(res.engine()).isEqualTo("rule-keywords-prototype");
        assertThat(res.answer()).contains("138 比 86");
        assertThat(res.aiMeta()).containsEntry("provider", "rule").containsEntry("status", "rule_only");
        verifyNoInteractions(client);
    }

    @Test
    void missingKeyFallsBackToRuleEngine() {
        HealthService healthService = mock(HealthService.class);
        when(healthService.latestBloodPressure(1L)).thenReturn(bpRecord());
        DeepSeekIntentClient client = mock(DeepSeekIntentClient.class);
        when(client.classify(any())).thenReturn(DeepSeekResult.failure("disabled"));

        VoiceIntentService.VoiceQueryResponse res = service(client, healthService)
                .query("上次血压", 1L, "auto");

        assertThat(res.engine()).isEqualTo("rule-keywords-prototype");
        assertThat(res.answer()).contains("138 比 86");
        assertThat(res.aiMeta()).containsEntry("status", "deepseek_unavailable").containsEntry("fallback", true);
    }
}
