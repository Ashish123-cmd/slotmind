package com.slotmind.repository;

import com.slotmind.domain.model.RescheduleSuggestion;
import com.slotmind.domain.model.SuggestionStatus;
import com.slotmind.domain.model.TriggerReason;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/** Dedupe and oldest-first reads (AC-AGT-07, AC-API-04) arrive with their own prompts. */
public interface SuggestionRepository extends JpaRepository<RescheduleSuggestion, String> {

    Optional<RescheduleSuggestion> findTopByOrderByIdDesc();

    List<RescheduleSuggestion> findByAppointmentIdAndStatus(String appointmentId, SuggestionStatus status);

    List<RescheduleSuggestion> findByAppointmentIdAndStatusAndIdNot(
            String appointmentId, SuggestionStatus status, String excludedId);

    List<RescheduleSuggestion> findByStatusOrderByCreatedAtAscIdAsc(SuggestionStatus status);

    List<RescheduleSuggestion> findAllByOrderByCreatedAtAscIdAsc();

    boolean existsByAppointmentIdAndTriggerReasonAndStatus(
            String appointmentId, TriggerReason triggerReason, SuggestionStatus status);
}
