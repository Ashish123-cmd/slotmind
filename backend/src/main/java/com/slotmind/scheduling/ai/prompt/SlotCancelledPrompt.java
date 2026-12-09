package com.slotmind.scheduling.ai.prompt;

import com.slotmind.scheduling.RescheduleRequest;
import org.springframework.stereotype.Component;

@Component
public class SlotCancelledPrompt {

    public String build(RescheduleRequest request) {
        return SchedulingPromptContext.render(request,
                "The current appointment time was cancelled. Keep the same clinician when possible; "
                        + "choose another clinician of the same specialty only if needed.");
    }
}
