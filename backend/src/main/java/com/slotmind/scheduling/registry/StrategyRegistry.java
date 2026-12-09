package com.slotmind.scheduling.registry;

import com.slotmind.config.SchedulingProperties;
import com.slotmind.domain.model.StrategyType;
import com.slotmind.scheduling.SchedulingStrategy;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Component
public class StrategyRegistry {

    private final Map<StrategyType, SchedulingStrategy> strategies = new LinkedHashMap<>();

    public StrategyRegistry() {
    }

    public StrategyRegistry(List<SchedulingStrategy> strategies) {
        for (SchedulingStrategy strategy : strategies) {
            register(strategy);
        }
    }

    public StrategyRegistry(Map<StrategyType, SchedulingStrategy> strategies) {
        strategies.forEach((type, strategy) -> {
            if (strategy.type() != type) {
                throw new IllegalStateException("Strategy map key " + type
                        + " does not match strategy type " + strategy.type());
            }
            register(strategy);
        });
    }

    @Autowired
    public StrategyRegistry(List<SchedulingStrategy> strategies, SchedulingProperties properties) {
        this(strategies);
        StrategyType configured = properties.getStrategy();
        if (!contains(configured)) {
            throw new IllegalStateException(
                    "Missing scheduling strategy bean for configured type " + configured);
        }
    }

    public void register(SchedulingStrategy strategy) {
        Objects.requireNonNull(strategy, "strategy");
        StrategyType type = Objects.requireNonNull(strategy.type(), "strategy type");
        SchedulingStrategy previous = strategies.putIfAbsent(type, strategy);
        if (previous != null) {
            throw new IllegalStateException("Duplicate scheduling strategy for type " + type);
        }
    }

    public SchedulingStrategy resolve(StrategyType type) {
        SchedulingStrategy strategy = strategies.get(type);
        if (strategy == null) {
            throw new IllegalStateException("Missing scheduling strategy bean for configured type " + type);
        }
        return strategy;
    }

    public SchedulingStrategy get(StrategyType type) {
        return resolve(type);
    }

    public boolean contains(StrategyType type) {
        return strategies.containsKey(type);
    }

    public Map<StrategyType, SchedulingStrategy> all() {
        return Map.copyOf(strategies);
    }
}
