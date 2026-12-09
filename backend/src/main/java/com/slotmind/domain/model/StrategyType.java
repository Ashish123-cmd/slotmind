package com.slotmind.domain.model;

/**
 * Which scheduling strategy produced a suggestion (AC-ENG-10, AC-AGT-09).
 *
 * <p>Recorded per suggestion — never inferred later — because it is the audit trail for the demo's most
 * important claim: when the LLM is unavailable the rule engine answers instead
 * ({@code strategyUsed = RULE_BASED}), and the desk can see which one it got.
 */
public enum StrategyType {

    RULE_BASED,
    AI,
    ROOM_AWARE
}
