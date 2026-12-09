package com.slotmind.scheduling.ai.prompt;

import com.slotmind.domain.model.Provider;
import com.slotmind.domain.model.Slot;
import com.slotmind.scheduling.RescheduleRequest;

import java.time.format.DateTimeFormatter;
import java.util.List;

final class SchedulingPromptContext {

    private static final DateTimeFormatter ISO_TIME = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    private SchedulingPromptContext() {
    }

    static String render(RescheduleRequest request, String instruction) {
        StringBuilder prompt = new StringBuilder()
                .append("You help a clinic coordinator find a patient-friendly rebooking option.\n")
                .append("Patient: ").append(request.getPatientName()).append('\n')
                .append("Appointment type and urgency: ").append(request.getAppointmentType()).append('\n')
                .append("Appointment duration: ").append(request.getDurationMinutes()).append(" minutes\n")
                .append("Current appointment: ")
                .append(request.getCurrentSlot().getStartTime().format(ISO_TIME))
                .append(" with ").append(request.getCurrentProvider().getName()).append('\n')
                .append("Trigger reason: ").append(request.getTriggerReason()).append('\n')
                .append("Candidate slots:\n");

        List<Slot> candidates = request.getCandidateSlots();
        if (candidates.isEmpty()) {
            prompt.append("- none\n");
        } else {
            candidates.forEach(slot -> prompt.append("- ")
                    .append(slot.getId()).append(" | ")
                    .append(slot.getStartTime().format(ISO_TIME)).append(" | ")
                    .append(slot.getDurationMinutes()).append(" minutes | ")
                    .append(slot.getProvider().getId()).append(" | ")
                    .append(slot.getProvider().getName()).append(" | specialty ")
                    .append(slot.getProvider().getSpecialty()).append(" | status ")
                    .append(slot.getProvider().getStatus()).append('\n'));
        }

        prompt.append("Provider roster:\n");
        List<Provider> providers = request.getProviderRoster();
        if (providers.isEmpty()) {
            prompt.append("- none\n");
        } else {
            providers.forEach(provider -> prompt.append("- ")
                    .append(provider.getId()).append(" | ")
                    .append(provider.getName()).append(" | specialty ")
                    .append(provider.getSpecialty()).append(" | status ")
                    .append(provider.getStatus()).append('\n'));
        }

        return prompt.append("Instruction: ").append(instruction).append('\n')
                .append("Return one JSON object with slotId, alternateProviderId (or null), confidence ")
                .append("from 0 to 1, and patient-friendly reasoning. Do not put ids or internal status ")
                .append("names in reasoning.")
                .toString();
    }
}
