package com.slotmind.ai;

import java.util.Optional;

/** Network-free gateway used unless an application supplies a real implementation. */
public final class NoopLlmGateway implements LlmGateway {

    @Override
    public Optional<String> complete(String prompt) {
        return Optional.empty();
    }
}
