package com.slotmind.config;

import com.slotmind.ai.LlmGateway;
import com.slotmind.ai.NoopLlmGateway;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class LlmGatewayConfiguration {

    @Bean
    @ConditionalOnMissingBean(LlmGateway.class)
    public LlmGateway noopLlmGateway() {
        return new NoopLlmGateway();
    }
}
