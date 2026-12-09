package com.slotmind.ai;

import java.io.IOException;
import java.util.Optional;

/** Boundary for optional language-model integrations. */
public interface LlmGateway {

    Optional<String> complete(String prompt) throws IOException;
}
