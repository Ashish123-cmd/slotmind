package com.slotmind.web;

import com.slotmind.domain.model.RescheduleSuggestion;
import com.slotmind.domain.model.SuggestionStatus;
import com.slotmind.repository.SuggestionRepository;
import com.slotmind.service.AcceptSuggestionService;
import com.slotmind.service.SuggestService;
import com.slotmind.web.dto.SuggestionResponse;
import com.slotmind.web.dto.SuggestionStatusRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Objects;

@RestController
public class SuggestionController {

    private final SuggestService suggestService;
    private final AcceptSuggestionService acceptSuggestionService;
    private final SuggestionRepository suggestionRepository;

    public SuggestionController(SuggestService suggestService, AcceptSuggestionService acceptSuggestionService,
                               SuggestionRepository suggestionRepository) {
        this.suggestService = Objects.requireNonNull(suggestService, "suggestService");
        this.acceptSuggestionService = Objects.requireNonNull(acceptSuggestionService, "acceptSuggestionService");
        this.suggestionRepository = Objects.requireNonNull(suggestionRepository, "suggestionRepository");
    }

    @PostMapping("/appointments/{id}/suggest")
    public ResponseEntity<SuggestionResponse> suggest(@PathVariable String id) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(SuggestionResponse.from(suggestService.suggest(id)));
    }

    @GetMapping("/suggestions")
    public List<SuggestionResponse> list(@RequestParam(required = false) SuggestionStatus status) {
        List<RescheduleSuggestion> suggestions = status == null
                ? suggestionRepository.findAllByOrderByCreatedAtAscIdAsc()
                : suggestionRepository.findByStatusOrderByCreatedAtAscIdAsc(status);
        return suggestions.stream().map(SuggestionResponse::from).toList();
    }

    @PatchMapping("/suggestions/{id}")
    public SuggestionResponse decide(@PathVariable String id, @RequestBody SuggestionStatusRequest request) {
        if (request == null || request.status() == null) {
            throw ValidationFailedException.of("status", "is required");
        }
        RescheduleSuggestion result = switch (request.status()) {
            case ACCEPTED -> acceptSuggestionService.accept(id);
            case REJECTED -> acceptSuggestionService.reject(id);
            case PENDING, SUPERSEDED -> throw ValidationFailedException.of(
                    "status", "must be ACCEPTED or REJECTED");
        };
        return SuggestionResponse.from(result);
    }

    @GetMapping("/suggestions/{id}")
    public SuggestionResponse get(@PathVariable String id) {
        return suggestionRepository.findById(id)
                .map(SuggestionResponse::from)
                .orElseThrow(() -> com.slotmind.domain.exception.ResourceNotFound.suggestion(id));
    }
}
