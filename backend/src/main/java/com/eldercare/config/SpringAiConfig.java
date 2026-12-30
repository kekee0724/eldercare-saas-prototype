package com.eldercare.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * Spring AI 手动装配：仅当进程环境变量 DEEPSEEK_API_KEY 存在时创建 ChatClient。
 * 无 Key 时完全不创建 Spring AI 模型 Bean，业务侧由 VoiceIntentService 降级离线规则引擎，
 * 保证 mvn test 与离线启动零外呼、零异常。
 */
@Configuration
public class SpringAiConfig {

    public static class DeepSeekEnvCondition implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            String key = System.getenv("DEEPSEEK_API_KEY");
            return key != null && !key.isBlank();
        }
    }

    @Bean
    @Conditional(DeepSeekEnvCondition.class)
    public ChatClient deepSeekChatClient() {
        String apiKey = System.getenv("DEEPSEEK_API_KEY");
        // Spring AI 1.1.2 默认追加 /v1/chat/completions，故 baseUrl 只到域名根
        OpenAiApi api = OpenAiApi.builder()
                .baseUrl("https://api.deepseek.com")
                .apiKey(apiKey)
                .build();
        OpenAiChatModel model = OpenAiChatModel.builder()
                .openAiApi(api)
                .defaultOptions(OpenAiChatOptions.builder()
                        .model("deepseek-chat")
                        .temperature(0.0)
                        .build())
                .build();
        return ChatClient.builder(model).build();
    }
}
