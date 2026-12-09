package com.slotmind.scheduling.ai;

import com.slotmind.domain.model.Provider;
import com.slotmind.domain.model.Slot;
import org.springframework.stereotype.Component;

import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.regex.Pattern;

@Component
public class ReasoningSanitiser {

    private static final Pattern INTERNAL_ID = Pattern.compile(
            "\\b(?:APT|PRV|SLT)-[A-Z0-9-]+\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern INTERNAL_STATUS = Pattern.compile(
            "\\b(?:PROVIDER_OFFLINE|SLOT_CANCELLED|RESCHEDULE_PENDING|BOOKED|CANCELLED)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final DateTimeFormatter PATIENT_TIME =
            DateTimeFormatter.ofPattern("h:mm a 'on' MMM d", Locale.ENGLISH);

    public String sanitise(String reasoning, Slot slot) {
        String cleaned = reasoning == null ? "" : reasoning
                .replaceAll("(?i)PROVIDER_OFFLINE", "your clinician is unavailable")
                .replaceAll("(?i)SLOT_CANCELLED", "your appointment time is no longer available")
                .replaceAll("(?i)RESCHEDULE_PENDING", "your appointment needs a new time");
        cleaned = INTERNAL_ID.matcher(cleaned).replaceAll("your appointment");
        cleaned = INTERNAL_STATUS.matcher(cleaned).replaceAll("unavailable");
        cleaned = WHITESPACE.matcher(cleaned).replaceAll(" ").trim();
        if (cleaned.length() < 40) {
            cleaned = template(slot);
        }
        if (cleaned.length() > 400) {
            cleaned = cleaned.substring(0, 400).trim();
        }
        return cleaned;
    }

    private String template(Slot slot) {
        Provider provider = slot.getProvider();
        return provider.getName() + " can see you at " + slot.getStartTime().format(PATIENT_TIME)
                + ". This appointment time is available for your care.";
    }
}
