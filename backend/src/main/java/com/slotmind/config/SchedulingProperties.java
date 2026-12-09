package com.slotmind.config;

import com.slotmind.domain.model.StrategyType;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "slotmind.scheduling")
public class SchedulingProperties {

    private StrategyType strategy = StrategyType.RULE_BASED;

    public StrategyType getStrategy() {
        return strategy;
    }

    public void setStrategy(StrategyType strategy) {
        this.strategy = strategy == null ? StrategyType.RULE_BASED : strategy;
    }

}
