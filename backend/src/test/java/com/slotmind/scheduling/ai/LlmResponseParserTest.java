package com.slotmind.scheduling.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("AC-AI-03 LLM response parser")
class LlmResponseParserTest {

    private final LlmResponseParser parser = new LlmResponseParser(new ObjectMapper());
    private static final String JSON =
            "{\"slotId\":\"SLT-005\",\"alternateProviderId\":\"PRV-004\","
                    + "\"confidence\":0.91,\"reasoning\":\"An earlier visit is available.\"}";

    @Test
    @DisplayName("AC-AI-03 clean, fenced and prose-wrapped JSON parse equivalently")
    void parsesResponseVariations() {
        Optional<AiRecommendation> clean = parser.parse(JSON);

        assertThat(parser.parse("```json\n" + JSON + "\n```")).isEqualTo(clean);
        assertThat(parser.parse("Here is the best option:\n" + JSON + "\nI hope that helps."))
                .isEqualTo(clean);
        assertThat(clean).contains(new AiRecommendation("SLT-005", "PRV-004", 0.91,
                "An earlier visit is available."));
    }

    @Test
    @DisplayName("AC-AI-03 alternateProviderId may be omitted")
    void alternateProviderIsOptional() {
        assertThat(parser.parse("{\"slotId\":\"SLT-005\",\"confidence\":0.8,"
                + "\"reasoning\":\"An earlier visit is available.\"}"))
                .contains(new AiRecommendation("SLT-005", null, 0.8,
                        "An earlier visit is available."));
    }

    @Test
    @DisplayName("AC-AI-07 malformed or incomplete JSON is rejected")
    void rejectsMalformedOrIncompleteJson() {
        assertThat(parser.parse("not json")).isEmpty();
        assertThat(parser.parse("{\"slotId\":\"SLT-005\"}")).isEmpty();
    }
}
