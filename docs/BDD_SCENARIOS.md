# SlotMind — BDD Scenarios (Gherkin)

Every scenario is written against the **Addendum A seed** unless a `Given the following slots exist` step
overrides it. Each scenario is tagged with the acceptance criteria it proves.

## Two ways to run these

**Mode A — documentation + JUnit mirror (recommended for a 5-hour solo run).**
Paste the Gherkin into `docs/BDD_SCENARIOS.md`, then name your JUnit tests after the scenarios:

```java
@Nested @DisplayName("Feature: provider goes offline")
class ProviderOffline {
    @Test @DisplayName("S1 · offline provider creates a suggestion for every confirmed appointment")
    void offlineProviderCreatesSuggestions() { ... }
}
```

Zero setup cost, and `@DisplayName` reads like Gherkin in the surefire report you show in the demo.

**Mode B — executable Cucumber (≈25 min setup, one prompt: `P-02b`).**
`io.cucumber:cucumber-java` + `cucumber-spring` + `cucumber-junit-platform-engine`, features in
`backend/src/test/resources/features/`, step definitions in `backend/src/test/java/.../bdd/`.
Useful if the judges ask "are these tests or just prose?" — the answer becomes "they execute".

Tags: `@p0` demo path · `@p1` edge · `@p2` bonus · `@manual` UI walkthrough.

## Shared vocabulary (step glossary)

| Term | Meaning in this system |
|---|---|
| *affected appointment* | an appointment with status `CONFIRMED` whose provider just went `OFFLINE`, or whose slot just became `CANCELLED` |
| *candidate slot* | a slot the engine may recommend: status `OPEN`, provider not `OFFLINE`, duration ≥ appointment duration, start time in the future, not the appointment's current slot |
| *suggestion* | a persisted `RescheduleSuggestion` in status `PENDING`, `ACCEPTED`, `REJECTED` or `SUPERSEDED` |
| *degraded suggestion* | a suggestion whose `strategyUsed` is `RULE_BASED` although the configured strategy is `AI` |
| *no-option suggestion* | a `PENDING` suggestion with `recommendedSlotId = null`, `confidence = 0.0` and human-readable escalation reasoning |
| *the loop* | the async agentic handler that turns a status change into suggestions |

---

## Feature: Book an appointment

```gherkin
@booking @p0
Feature: Front desk books a patient into an open slot
  So that the clinic day is filled
  As a front-desk coordinator
  I want to book a patient onto an open slot of a chosen provider

  Background:
    Given the clinic is seeded with the SlotMind demo data

  Scenario: B1 · booking an open slot confirms the appointment and books the slot
    Given provider "PRV-004" is AVAILABLE
    And slot "SLT-005" is OPEN
    When I book "Maria Lopez" for "ROUTINE" with provider "PRV-004" on slot "SLT-005"
    Then the booking is accepted with status 201
    And the appointment is CONFIRMED
    And slot "SLT-005" is BOOKED

  Scenario: B2 · booking an already booked slot is rejected
    When I book "Maria Lopez" for "ROUTINE" with provider "PRV-001" on slot "SLT-001"
    Then the booking is rejected with status 409 and code "SLOT_NOT_AVAILABLE"
    And no appointment exists for "Maria Lopez"

  Scenario: B3 · booking a cancelled slot is rejected
    Given slot "SLT-005" is CANCELLED
    When I book "Maria Lopez" for "ROUTINE" with provider "PRV-004" on slot "SLT-005"
    Then the booking is rejected with status 409 and code "SLOT_NOT_AVAILABLE"

  Scenario: B4 · booking with an offline provider is rejected
    Given provider "PRV-004" is OFFLINE
    When I book "Maria Lopez" for "ROUTINE" with provider "PRV-004" on slot "SLT-005"
    Then the booking is rejected with status 409 and code "PROVIDER_OFFLINE"

  Scenario: B5 · booking a slot that belongs to another provider is rejected
    When I book "Maria Lopez" for "ROUTINE" with provider "PRV-002" on slot "SLT-005"
    Then the booking is rejected with status 400 and code "SLOT_PROVIDER_MISMATCH"

  Scenario Outline: B6 · invalid booking payloads are rejected
    When I book "<patient>" for "<type>" with provider "PRV-004" on slot "SLT-005"
    Then the booking is rejected with status 400 and code "VALIDATION_FAILED"

    Examples:
      | patient      | type       |
      | ""           | ROUTINE    |
      | Maria Lopez  | ""         |
      | Maria Lopez  | TELEPATHIC |

  Scenario: B7 · appointments can be listed by status
    When I list appointments with status "CONFIRMED"
    Then I see exactly 4 appointments
    And every appointment has status CONFIRMED
```

---

## Feature: A provider goes offline (the golden path)

```gherkin
@provider-offline @agentic @p0
Feature: Marking a provider OFFLINE re-schedules their day without anyone clicking a button
  So that a clinic does not lose an afternoon when a clinician calls in sick
  As a front-desk coordinator
  I want suggestions for every affected patient to appear by themselves

  Background:
    Given the clinic is seeded with the SlotMind demo data
    And the scheduling strategy is "RULE_BASED"

  Scenario: O1 · every confirmed appointment of the offline provider gets a suggestion
    Given provider "PRV-001" is BUSY
    When I set provider "PRV-001" status to "OFFLINE"
    Then the request returns before any suggestion exists
    And within 2 seconds 2 suggestions exist for "PRV-001"
    And both suggestions have triggerReason "PROVIDER_OFFLINE"
    And both suggestions have status "PENDING"
    And appointments "APT-001" and "APT-002" are both "RESCHEDULE_PENDING"
    And every suggestion names a recommended slot that is OPEN

  Scenario: O2 · the only open GENERAL slot is proposed for both patients
    When I set provider "PRV-001" status to "OFFLINE"
    Then within 2 seconds both suggestions recommend slot "SLT-005"
    And I can see that 2 suggestions compete for 1 open slot

  Scenario: O3 · a provider with no confirmed appointments produces nothing
    When I set provider "PRV-002" status to "OFFLINE"
    Then the request succeeds with status 200
    And within 1 second no suggestions exist
    And no appointment changes status

  Scenario: O4 · BUSY does not trigger re-scheduling
    When I set provider "PRV-003" status to "BUSY"
    Then no suggestions are created
    And appointment "APT-003" stays "CONFIRMED"

  Scenario: O5 · RESCHEDULED, COMPLETED and pending appointments are not re-processed
    Given appointment "APT-004" is "RESCHEDULED"
    And appointment "APT-003" is "COMPLETED"
    When I set provider "PRV-005" status to "OFFLINE"
    Then within 1 second no suggestion exists for "APT-004"
    And no suggestion exists for "APT-003"

  Scenario: O6 · triggering the same reason twice creates no duplicates
    When I set provider "PRV-001" status to "OFFLINE"
    And within 2 seconds 2 suggestions exist for "PRV-001"
    And I set provider "PRV-001" status to "AVAILABLE"
    And I set provider "PRV-001" status to "OFFLINE"
    Then there are still exactly 2 PENDING suggestions with triggerReason "PROVIDER_OFFLINE"

  Scenario: O7 · the loop only runs after the status change is committed
    Given a provider status change that fails validation
    When I set provider "PRV-001" status to "OFFLINE" and the transaction rolls back
    Then provider "PRV-001" is still "BUSY"
    And no suggestion exists

  Scenario: O8 · one failing appointment does not abort the batch
    Given the scheduling strategy throws for appointment "APT-001"
    When I set provider "PRV-001" status to "OFFLINE"
    Then within 2 seconds a suggestion exists for "APT-002"
    And the failure for "APT-001" is logged with its appointment id
```

---

## Feature: A slot is cancelled (room unavailable)

```gherkin
@slot-cancelled @agentic @p0
Feature: Cancelling a slot re-schedules the patient booked into it
  So that a lost room does not silently strand a patient
  As a front-desk coordinator
  I want a suggestion for the patient on that slot, preferring their own provider

  Background:
    Given the clinic is seeded with the SlotMind demo data
    And the scheduling strategy is "RULE_BASED"

  Scenario: C1 · cancelling a booked slot suggests a new slot for its appointment
    When I set slot "SLT-001" status to "CANCELLED"
    Then within 2 seconds exactly 1 suggestion exists
    And its triggerReason is "SLOT_CANCELLED"
    And it belongs to appointment "APT-001"
    And appointment "APT-001" is "RESCHEDULE_PENDING"

  Scenario: C2 · a cancelled empty slot produces no suggestion
    When I set slot "SLT-005" status to "CANCELLED"
    Then within 1 second no suggestions exist

  Scenario: C3 · the cancelled slot is never recommended as its own replacement
    When I set slot "SLT-001" status to "CANCELLED"
    Then within 2 seconds the suggestion for "APT-001" does not recommend "SLT-001"

  Scenario: C4 · same provider is preferred when their own slot is free
    Given provider "PRV-004" has an OPEN slot "SLT-007" at "+90 minutes"
    And the appointment of "Maria Lopez" sits on slot "SLT-005" of provider "PRV-004"
    When I set slot "SLT-005" status to "CANCELLED"
    Then the suggestion recommends slot "SLT-007"
    And the suggested provider is "PRV-004"

  Scenario: C5 · a second trigger reason may add a second suggestion
    When I set provider "PRV-001" status to "OFFLINE"
    And within 2 seconds 2 suggestions exist with triggerReason "PROVIDER_OFFLINE"
    And I set slot "SLT-001" status to "CANCELLED"
    Then appointment "APT-001" has a PENDING suggestion with triggerReason "SLOT_CANCELLED"
    And appointment "APT-001" still has its PENDING "PROVIDER_OFFLINE" suggestion
    And the front desk can see both
```

> `C4` is the only scenario that needs data outside Addendum A. It uses the fixture step
> `Given provider "PRV-004" has an OPEN slot ...` so `data.sql` stays untouched.

---

## Feature: Rule-based scheduling engine

```gherkin
@engine @rule-based @p0
Feature: The rule engine ranks rebook candidates
  So that the off-line path still works when the AI does not
  As a clinic
  I want a deterministic fallback that prefers the patient's own clinician

  Background:
    Given the clinic is seeded with the SlotMind demo data

  Scenario: E1 · own provider, nearest open slot wins
    Given provider "PRV-004" has OPEN slots "SLT-010" at "+200 minutes" and "SLT-011" at "+90 minutes"
    And appointment "APT-009" belongs to provider "PRV-004" and type "ROUTINE"
    When the engine recommends a slot for "APT-009"
    Then the first recommendation is slot "SLT-011"
    And it is flagged as same provider
    And its confidence is 0.90

  Scenario: E2 · no own availability falls back to the same specialty
    Given appointment "APT-001" belongs to provider "PRV-001" of specialty "GENERAL"
    And provider "PRV-001" has no OPEN slots
    And provider "PRV-004" of specialty "GENERAL" has OPEN slot "SLT-005"
    When the engine recommends a slot for "APT-001"
    Then the first recommendation is slot "SLT-005"
    And it is flagged as an alternate provider
    And its confidence is 0.75
    And its reasoning mentions the change of clinician

  Scenario: E3 · no same-specialty availability yields an empty recommendation
    Given appointment "APT-003" belongs to provider "PRV-003" of specialty "PEDIATRIC"
    And no other provider of specialty "PEDIATRIC" has OPEN slots
    When the engine recommends a slot for "APT-003"
    Then the recommendation list is empty
    And no exception is raised

  Scenario Outline: E4 · invalid candidates never appear
    Given a slot that is "<condition>"
    When the engine recommends a slot for "APT-001"
    Then that slot is not recommended

    Examples:
      | condition                    |
      | BOOKED                       |
      | CANCELLED                    |
      | in the past                  |
      | the appointment's own slot   |
      | shorter than the appointment |
      | owned by an OFFLINE provider |

  Scenario: E5 · BUSY providers stay eligible
    Given provider "PRV-004" is BUSY and has OPEN slot "SLT-005"
    When the engine recommends a slot for "APT-001"
    Then slot "SLT-005" is recommended

  Scenario: E6 · ordering is deterministic
    When the engine recommends a slot for "APT-001" twice
    Then both recommendation lists are identical in order
    And they are ordered by confidence, then start time, then slot id

  Scenario: E7 · the strategy is selected by configuration
    Given the scheduling strategy is "RULE_BASED"
    When I trigger a suggestion for "APT-001"
    Then the rule-based strategy handled the request
    And when the scheduling strategy is "AI" the AI strategy handles it instead
```

---

## Feature: AI scheduling advice

```gherkin
@ai @p0
Feature: The AI advisor recommends a slot with a patient-friendly explanation
  So that a coordinator can read the reasoning aloud on the phone
  As a front-desk coordinator
  I want a recommendation, a confidence and a sentence I can say out loud

  Background:
    Given the clinic is seeded with the SlotMind demo data

  Scenario: A1 · a valid AI answer becomes the top recommendation
    Given the scheduling strategy is "AI"
    And the AI returns slot "SLT-005" with confidence 0.88 and a plain-English reason
    When the engine recommends a slot for "APT-001" after a provider-offline trigger
    Then the first recommendation is slot "SLT-005"
    And its confidence is 0.88
    And the reasoning is the plain-English sentence

  Scenario: A2 · the two triggers use two different prompts
    Given the scheduling strategy is "AI"
    When I request a suggestion for "APT-001" after a provider-offline trigger
    Then the prompt asks whether another clinician could see the patient
    When I request a suggestion for "APT-001" after a slot-cancelled trigger
    Then the prompt asks for a new time with the same clinician where possible

  Scenario Outline: A3 · unusable AI answers are rejected
    Given the scheduling strategy is "AI"
    And the AI returns "<answer>"
    When the engine recommends a slot for "APT-001"
    Then no recommendation is accepted from the AI answer

    Examples:
      | answer                                                  |
      | slot "SLT-999" which does not exist                     |
      | slot "SLT-001" which is BOOKED and not a candidate      |
      | an alternate provider "PRV-005" whose status is OFFLINE  |
      | malformed JSON                                          |
      | a confidence of 4.2                                     |
      | an empty string                                         |

  Scenario: A4 · reasoning is safe to read aloud
    Given the AI returns reasoning "Reassigning APT-001 from SLT-001 to SLT-005 under PROVIDER_OFFLINE"
    When a suggestion is created for "APT-001"
    Then the stored reasoning contains no raw identifiers
    And the stored reasoning contains no internal status names
    And the stored reasoning is between 40 and 400 characters

  Scenario: A5 · the AI being unavailable never breaks the flow
    Given no LLM API key is configured
    And the scheduling strategy is "AI"
    When I set provider "PRV-001" status to "OFFLINE"
    Then within 2 seconds 2 suggestions exist for "PRV-001"
    And both suggestions are marked degraded
    And both suggestions were produced by the rule engine
```

---

## Feature: Graceful degradation of every failure mode

```gherkin
@fallback @p0
Feature: A failure produces a visible degraded suggestion, never silence
  So that the clinic never repeats today's "it fails silently" problem

  Background:
    Given the clinic is seeded with the SlotMind demo data

  Scenario: F1 · the AI strategy throwing falls back to the rule engine
    Given the scheduling strategy is "AI"
    And the AI gateway throws an exception
    When I trigger a suggestion for "APT-001"
    Then a PENDING suggestion exists
    And its strategyUsed is "RULE_BASED"
    And it is marked degraded

  Scenario: F2 · no candidate at all becomes a no-option escalation
    When I set provider "PRV-003" status to "OFFLINE"
    Then within 2 seconds a PENDING suggestion exists for "APT-003"
    And its recommended slot is empty
    And its confidence is 0.0
    And its reasoning asks a coordinator to contact the patient
    And appointment "APT-003" is "RESCHEDULE_PENDING"

  Scenario: F3 · a no-option suggestion cannot be accepted
    Given a no-option suggestion exists for "APT-003"
    When I accept that suggestion
    Then the request is rejected with status 409 and code "NOTHING_TO_ACCEPT"
    And the suggestion is still "PENDING"
```

---

## Feature: Accept and reject at the front desk

```gherkin
@accept @p0
Feature: Accepting a suggestion rebooks the patient atomically
  So that a coordinator never has to reconcile two systems
  As a front-desk coordinator
  I want one click to move the appointment, free the old slot and book the new one

  Background:
    Given the clinic is seeded with the SlotMind demo data
    And a PENDING suggestion exists for "APT-001" recommending slot "SLT-005"

  Scenario: A1 · accept moves all four things together
    When I accept that suggestion
    Then the request succeeds with status 200
    And appointment "APT-001" is "RESCHEDULED" on slot "SLT-005"
    And slot "SLT-001" is OPEN
    And slot "SLT-005" is BOOKED
    And the suggestion is "ACCEPTED"

  Scenario: A2 · rejecting does not touch any slot
    When I reject that suggestion
    Then the suggestion is "REJECTED"
    And appointment "APT-001" is still "RESCHEDULE_PENDING"
    And slot "SLT-001" is still BOOKED
    And slot "SLT-005" is still OPEN

  Scenario: A3 · a slot taken in the meantime cannot be double-booked
    Given slot "SLT-005" is already BOOKED by another appointment
    When I accept that suggestion
    Then the request is rejected with status 409 and code "SLOT_ALREADY_BOOKED"
    And appointment "APT-001" is still "RESCHEDULE_PENDING"
    And the suggestion is still "PENDING"

  Scenario: A4 · accepting a closed suggestion is refused
    Given the suggestion is already "REJECTED"
    When I accept that suggestion
    Then the request is rejected with status 409 and code "SUGGESTION_NOT_PENDING"

  Scenario: A5 · accepting the same suggestion twice fails the second time
    When I accept that suggestion
    And I accept that suggestion again
    Then the second request is rejected with status 409
    And slot "SLT-001" is OPEN and slot "SLT-005" is BOOKED exactly once

  Scenario: A6 · the sibling suggestion is superseded
    Given a second PENDING suggestion for "APT-001" exists recommending slot "SLT-004"
    When I accept the suggestion for "SLT-005"
    Then the suggestion for "SLT-004" is "SUPERSEDED"

  Scenario: A7 · failure mid-accept changes nothing
    Given the accept transaction fails after loading the slots
    When I accept that suggestion
    Then the request fails with status 500
    And appointment "APT-001" is still "RESCHEDULE_PENDING"
    And slot "SLT-001" is still BOOKED
    And slot "SLT-005" is still OPEN
```

---

## Feature: Two coordinators, one slot (the race)

```gherkin
@concurrency @p0
Feature: Concurrent accepts cannot double-book a slot
  So that two coordinators working the same list cannot corrupt the day
  As a clinic manager
  I want exactly one of two conflicting accepts to win

  Background:
    Given the clinic is seeded with the SlotMind demo data
    And a PENDING suggestion exists for "APT-001" recommending slot "SLT-005"
    And a PENDING suggestion exists for "APT-002" recommending slot "SLT-005"

  Scenario: R1 · the first accept wins and the second is refused
    When both suggestions are accepted at the same moment
    Then exactly one request succeeds
    And the other is rejected with status 409 and code "SLOT_ALREADY_BOOKED"
    And slot "SLT-005" is referenced by exactly one live appointment
    And the losing suggestion is still "PENDING"

  Scenario: R2 · a retry after the conflict can pick another slot
    Given the accept for "APT-002" failed with a conflict
    And a new PENDING suggestion exists for "APT-002" recommending slot "SLT-004"
    When I accept the new suggestion for "APT-002"
    Then the request succeeds and "APT-002" is "RESCHEDULED" on slot "SLT-004"
```

---

## Feature: The front desk screen

```gherkin
@ui @manual @p0
Feature: A coordinator works the affected list without leaving the screen
  So that the clinic stops calling patients one by one from a paper list
  As a front-desk coordinator
  I want the affected appointments, the reasoning and the two buttons in one place

  Background:
    Given the clinic is seeded with the SlotMind demo data
    And the scheduling strategy is "RULE_BASED"

  @ui @p0
  Scenario: U1 · the affected list shows everything a coordinator needs
    Given provider "PRV-001" went offline and 2 suggestions are pending
    When I open the front-desk screen
    Then I see 2 cards in the pending lane
    And each card shows the patient name, appointment type, original time, recommended time
    And each card shows the recommended clinician and a confidence percentage
    And each card shows the full reasoning sentence, unwrapped
    And each card shows a "Provider offline" badge

  Scenario: U2 · the badge distinguishes the three trigger reasons
    Given there is a PROVIDER_OFFLINE suggestion, a SLOT_CANCELLED suggestion and a manual suggestion
    When I open the front-desk screen
    Then I can tell the three apart by their badges
    And the manual badge reads "Requested manually"

  Scenario: U3 · accepting from the screen updates the slots behind it
    When I accept the first card
    Then the card disappears from the pending lane
    And the freed slot is shown as open in the slot panel
    And the newly booked slot is shown as booked, without a page reload

  Scenario: U4 · the conflict is explained, not hidden
    Given another coordinator booked that slot a second ago
    When I accept the card
    Then the card stays on screen
    And an inline message says that slot was just taken and offers to suggest again
    And nothing on screen claims the patient was rebooked

  Scenario: U5 · a no-option suggestion looks different
    Given provider "PRV-003" went offline
    When I open the front-desk screen
    Then the card for "Aisha Patel" is shown as an escalation
    And it offers no accept button
    And it tells me to call the patient

  Scenario: U6 · new suggestions arrive without a click
    Given I am looking at the screen with an empty pending lane
    When I set provider "PRV-001" offline from the provider panel
    Then within 10 seconds 2 new cards appear without me reloading

  Scenario: U7 · the coordinator can trigger the loop from the UI
    When I press "Set offline" on "Dr. Sarah Chen"
    Then the provider panel shows her as offline
    And the pending lane fills with suggestions

  Scenario: U8 · loading, empty and error states are shown honestly
    When the API is slow the pending lane shows a loading skeleton
    And when there are no affected appointments it says so explicitly
    And when the API fails it shows an error with a retry button
```

---

## Traceability index — which feature proves which criteria

Scenario IDs are unique **per feature**; when referring across the document use `Feature/ID`
(e.g. `AI/A1` is not `Accept/A1`).

| Feature | Scenarios | Proves |
|---|---|---|
| Book an appointment | `B1`–`B7` | AC-DOM-06…13, AC-API-05 |
| A provider goes offline | `O1`–`O8` | AC-AGT-01…05, AC-AGT-07, AC-AGT-11, AC-AGT-12 |
| A slot is cancelled | `C1`–`C5` | AC-AGT-06, AC-AGT-08, AC-ENG-05 (own slot excluded) |
| Rule-based scheduling engine | `E1`–`E7` | AC-ENG-01…12, AC-DOM-15 |
| AI scheduling advice | `AI/A1`–`AI/A5` | AC-AI-01…10 |
| Graceful degradation | `F1`–`F3` | AC-AGT-09, AC-AGT-10, AC-CONC-10 |
| Accept and reject | `Accept/A1`–`Accept/A7` | AC-CONC-01, 03, 04, 05, 06, 07, 08, 12 |
| Two coordinators, one slot | `R1`–`R2` | AC-CONC-02, AC-CONC-09, AGT-3 |
| The front desk screen | `U1`–`U8` | AC-UI-01…10 |

### Mapping a scenario to a JUnit class (Mode A)

| Feature | Test class |
|---|---|
| Book an appointment | `BookingApiTest` / `BookingRulesTest` |
| Provider offline | `ProviderOfflineLoopTest` |
| Slot cancelled | `SlotCancelledLoopTest` |
| Rule engine | `RuleBasedSchedulingStrategyTest`, `CandidateSlotsTest` |
| AI advice | `AiSchedulingStrategyTest`, `PromptBuilderTest` |
| Degradation | `FallbackOrchestrationTest` |
| Accept / reject | `AcceptSuggestionServiceTest` |
| Race | `ConcurrentAcceptTest` |
| Front desk | `PendingLane.test.tsx`, `ProviderPanel.test.tsx` |

### The four tests that are actually your demo

If you only show a judge four green tests, show these — they are the ones the brief's own
"Walkthrough traces" line asks for:

1. `ProviderOfflineLoopTest.createsSuggestionForEveryConfirmedAppointment` (AC-AGT-02, AC-AGT-04)
2. `AcceptSuggestionServiceTest.freesOldSlotAndBooksNewOneAtomically` (AC-CONC-01)
3. `ConcurrentAcceptTest.onlyOneAcceptWinsForTheSameSlot` (AC-CONC-02, AC-CONC-09)
4. `FallbackOrchestrationTest.persistsDegradedSuggestionWhenLlmFails` (AC-AGT-09)





