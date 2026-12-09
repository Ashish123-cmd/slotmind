package com.slotmind.scheduling.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Optional;

@Component
public class LlmResponseParser {

    private final ObjectMapper objectMapper;

    public LlmResponseParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public Optional<AiRecommendation> parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        int start = raw.indexOf('{');
        int end = raw.lastIndexOf('}');
        if (start < 0 || end < start) {
            return Optional.empty();
        }

        try {
            JsonNode json = objectMapper.readTree(raw.substring(start, end + 1));
            JsonNode slotId = json.get("slotId");
            JsonNode confidence = json.get("confidence");
            JsonNode reasoning = json.get("reasoning");
            JsonNode alternateProviderId = json.get("alternateProviderId");
            if (!json.isObject()
                    || slotId == null || !slotId.isTextual() || slotId.asText().isBlank()
                    || confidence == null || !confidence.isNumber()
                    || reasoning == null || !reasoning.isTextual() || reasoning.asText().isBlank()
                    || (alternateProviderId != null && !alternateProviderId.isNull()
                    && !alternateProviderId.isTextual())) {
                return Optional.empty();
            }

            double score = confidence.doubleValue();
            if (!Double.isFinite(score)) {
                return Optional.empty();
            }
            String alternateId = alternateProviderId == null || alternateProviderId.isNull()
                    ? null
                    : alternateProviderId.asText();
            return Optional.of(new AiRecommendation(slotId.asText(), alternateId, score,
                    reasoning.asText()));
        } catch (IOException ex) {
            return Optional.empty();
        }
    }
}
