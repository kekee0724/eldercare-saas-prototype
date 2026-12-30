package com.eldercare;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** 后端限流验证：auth 桶每分钟 2 次，第 3 次起返回 429。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "app.rate-limit.auth-per-minute=2")
class RateLimitTest {
    @Autowired MockMvc mockMvc;

    @Test
    void authRateLimitTriggers429() throws Exception {
        String isolatedIp = "198.51.100." + (System.nanoTime() % 200 + 10);
        int ok = 0, limited = 0;
        for (int i = 0; i < 5; i++) {
            int status = mockMvc.perform(post("/api/auth/demo-login").header("X-Forwarded-For", isolatedIp))
                    .andReturn().getResponse().getStatus();
            if (status == 200) ok++;
            if (status == 429) limited++;
        }
        org.assertj.core.api.Assertions.assertThat(ok).isLessThanOrEqualTo(2);
        org.assertj.core.api.Assertions.assertThat(limited).isGreaterThanOrEqualTo(1);
    }
}
