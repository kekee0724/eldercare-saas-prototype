package com.eldercare.admin.ai;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** 验证 erupt-ai @AiToolbox 注册的 QUERY_LATEST_BP 工具可查到业务后端 MySQL 最新血压。 */
class ElderCareAiToolsTest {

    @Test
    void queryLatestBpToolReadsBackendRecord() {
        ElderCareAiTools tools = new ElderCareAiTools("http://127.0.0.1:8081");
        String result = tools.QUERY_LATEST_BP(1L);
        assertThat(result).contains("\"systolic\":138").contains("\"diastolic\":86").contains("\"tenantId\":\"T-DEMO-001\"");
    }
}
