package com.slotmind.repository;

import com.slotmind.domain.model.RescheduleSuggestion;
import org.springframework.data.jpa.repository.JpaRepository;

/** Dedupe and oldest-first reads (AC-AGT-07, AC-API-04) arrive with their own prompts. */
public interface SuggestionRepository extends JpaRepository<RescheduleSuggestion, String> {
}
