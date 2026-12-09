package com.slotmind.scheduling.ai.prompt;

import com.slotmind.scheduling.RescheduleRequest;
import org.springframework.stereotype.Component;

@Component
public class OfflinePrompt {

    public String build(RescheduleRequest request) {
        return SchedulingPromptContext.render(request,
                "The current clinician is unavailable. An alternate clinician of the same specialty "
                        + "is acceptable when the original clinician has no suitable candidate slot.");
    }
}
