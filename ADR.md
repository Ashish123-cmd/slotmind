# SlotMind Architecture Decision Record

**Status:** Accepted for the current implementation<br>
**Date:** 2026-12-09<br>
**Repository:** [Ashish123-cmd/slotmind](https://github.com/Ashish123-cmd/slotmind) (public)

This is the as-built record for the Phase 0-7 implementation. `docs/ADR_DECISIONS.md` contains the original
decision prompts; this document records the decisions, their tradeoffs, and evidence in the code. Paths and
line numbers below are relative to the repository root.

## System context

SlotMind helps a clinic coordinator rebook confirmed appointments when a clinician becomes unavailable or an
appointment slot is cancelled. The backend is a Java 17 / Spring Boot service backed by an in-memory H2
database for the demo. A React/Vite dashboard polls the API and lets the coordinator review, accept, reject,
or regenerate suggestions.

The central constraints are: never recommend a slot that is not currently eligible; never double-book a slot
when two suggestions collide; do not make a status-change request wait for the rebooking loop; and show an
explicit escalation when there is no suitable slot. The default configuration uses the deterministic rule
strategy and has no external LLM dependency.

## ADR-1 - Where does scheduling logic live?

**Context.** Candidate validity and recommendation ranking are different concerns. Duplicating the
availability rules in each strategy would make strategies disagree and would make the rules harder to test.

**Options.** (a) Put all scheduling logic in a conditional-heavy service. (b) Let each strategy query the
database and decide which slots are eligible. (c) Keep orchestration in `SuggestService`, centralize
eligibility in `CandidateSlots`, and let strategies rank the resulting request candidates.

**Decision.** Choose (c). `CandidateSlots` accepts only open, future, non-current slots of sufficient duration
whose provider is not offline, then sorts deterministically. `SchedulingStrategy` is the strategy boundary;
`SuggestService` loads the world, resolves a strategy, and persists the resulting suggestion.

**Tradeoffs.** The extra request and strategy types add indirection. In return, the invariant is enforced once
and strategies remain replaceable without owning persistence.

**Evidence:** `backend/src/main/java/com/slotmind/scheduling/CandidateSlots.java:46`;
`backend/src/main/java/com/slotmind/scheduling/SchedulingStrategy.java:8`;
`backend/src/main/java/com/slotmind/service/SuggestService.java:127`.

## ADR-2 - How is the scheduling strategy selected?

**Context.** The HTTP/manual path and the asynchronous trigger path must use the same configured strategy.
A strategy must not silently disappear because a bean was missing or duplicated.

**Options.** (a) Branch on a configuration string in each caller. (b) Inject one fixed strategy. (c) Register
all strategy beans by type and resolve the configured strategy when a suggestion is generated.

**Decision.** Choose (c). `SchedulingProperties` owns `slotmind.scheduling.strategy`; `StrategyRegistry`
indexes the strategy beans and rejects duplicate or missing configured types. `SuggestService` resolves the
configured type on each suggestion request, so manual and trigger-driven work share the selection.

**Tradeoffs.** The registry and enum are a small maintenance cost. A configuration error is surfaced during
application startup rather than becoming a request-time null or silent fallback.

**Evidence:** `backend/src/main/java/com/slotmind/config/SchedulingProperties.java:9`;
`backend/src/main/java/com/slotmind/scheduling/registry/StrategyRegistry.java:39`;
`backend/src/main/java/com/slotmind/scheduling/registry/StrategyRegistry.java:57`;
`backend/src/main/java/com/slotmind/service/SuggestService.java:129`.

## ADR-3 - How is accept transactional and double-book-proof?

**Context.** Two different appointments can be recommended for the same open slot. A check performed only
when the recommendation is created is stale by the time a coordinator accepts it.

**Options.** (a) Read-check-write without locking. (b) Serialize requests inside one JVM. (c) Use a
database lock. (d) Re-check the slot in the accept transaction and use optimistic versioning.

**Decision.** Choose (d). `AcceptSuggestionService.accept` requires a pending suggestion and pending
appointment, re-checks that the target slot is open, then changes the appointment, old and new slots, and
suggestion in one transaction. `Slot.@Version` detects a concurrent stale update. Domain conflicts and
optimistic-lock failures become HTTP 409 responses; a losing transaction rolls back and does not claim
success.

**Tradeoffs.** A coordinator may need to refresh and choose another suggestion after a conflict. That is
preferable to hiding contention or allowing a double booking, and the guarantee is not limited to one JVM.

**Evidence:** `backend/src/main/java/com/slotmind/domain/model/Slot.java:53`;
`backend/src/main/java/com/slotmind/service/AcceptSuggestionService.java:35`;
`backend/src/main/java/com/slotmind/service/AcceptSuggestionService.java:68`;
`backend/src/main/java/com/slotmind/web/GlobalExceptionHandler.java:115`;
`backend/src/main/java/com/slotmind/web/GlobalExceptionHandler.java:121`;
`backend/src/test/java/com/slotmind/service/ConcurrentAcceptTest.java:63`.

## ADR-4 - One loop or two for the two triggers?

**Context.** Provider offline can affect several confirmed appointments; a cancelled slot affects the live
appointment or appointments on that slot. Both cases need the same per-appointment suggestion pipeline.

**Options.** (a) Implement separate scheduling loops. (b) Run the loop synchronously inside each status
request. (c) Publish status-change events and feed both into one after-commit asynchronous dispatcher.

**Decision.** Choose (c). Provider and slot services publish events in their write transactions.
`RescheduleAgent` listens after commit, limits work to provider-offline and slot-cancelled transitions, and
hands a supplier of affected appointment IDs to `TriggerDispatcher`. The executor evaluates that supplier
on its worker thread; each appointment is processed independently, so one failure does not abort the batch.
Repeated pending work is deduplicated by appointment, trigger reason, and pending status. Suggestion-ID
collisions are retried up to three times before that appointment is logged as failed.

**Tradeoffs.** The in-memory executor is not durable: a process crash between commit and dispatch can lose a
batch. An outbox is deferred; the current choice keeps the request path fast and the two triggers testable.

**Evidence:** `backend/src/main/java/com/slotmind/service/ProviderService.java:45`;
`backend/src/main/java/com/slotmind/service/SlotService.java:51`;
`backend/src/main/java/com/slotmind/agent/RescheduleAgent.java:60`;
`backend/src/main/java/com/slotmind/agent/RescheduleAgent.java:75`;
`backend/src/main/java/com/slotmind/agent/TriggerDispatcher.java:65`;
`backend/src/main/java/com/slotmind/agent/TriggerDispatcher.java:81`;
`backend/src/main/java/com/slotmind/agent/TriggerDispatcher.java:97`;
`backend/src/test/java/com/slotmind/agent/AgentAsynchronyTest.java:45`;
`backend/src/test/java/com/slotmind/agent/AgentAfterCommitTest.java:42`.

## ADR-5 - Where do future scheduling constraints fit, and what is excluded?

**Context.** Rooms, equipment, patient preferences, duration rules, provider capacity, and clinic routing
could all affect availability. Building them before the core scheduling and acceptance flows work would
expand the current scope.

**Options.** (a) Add speculative room and clinic models now. (b) Put future concerns in unrelated services.
(c) Keep a strategy seam and a single candidate-validity boundary, and defer features that have no current
acceptance requirement.

**Decision.** Choose (c). A future `RoomConstraintStrategy` can implement `SchedulingStrategy` and select
from the candidate list; it is **not implemented in this sprint**. Variable duration and provider-cap rules
belong at the candidate boundary. Patient preference can later be added to `RescheduleRequest`.

**Explicit exclusions.**

- **Sprint 2:** room/equipment constraints, patient time-of-day preferences, variable duration by appointment
  type, and provider daily caps.
- **Sprint 3:** waitlist auto-fill, notifications, multi-clinic routing, and a patient portal.
- **Current production hardening deferred:** authentication and roles, a durable outbox, pagination, a real
  external LLM integration, and its rate/cost/timeout controls.

**Tradeoffs.** The system is intentionally small and not yet a production clinic platform. The strategy and
candidate seams avoid committing to speculative persistence models, but the deferred features will require
new data, security, and operational work rather than being enabled by configuration alone.

**Evidence:** `backend/src/main/java/com/slotmind/scheduling/SchedulingStrategy.java:8`;
`backend/src/main/java/com/slotmind/scheduling/CandidateSlots.java:46`;
`backend/src/main/java/com/slotmind/scheduling/registry/StrategyRegistry.java:57`;
`backend/src/main/java/com/slotmind/scheduling/RescheduleRequest.java:25`.

## ADR-6 - How is AI-generated reasoning made safe to read to a patient?

**Context.** A coordinator may read a suggestion aloud. Raw model output could contain internal IDs, status
names, unsupported claims, or an invalid slot.

**Options.** (a) Display the model output unchanged. (b) Ask for patient-friendly wording in the prompt.
(c) Give the model a constrained prompt, validate its choice against the request and current persisted
availability, sanitize its reasoning, and fall back to the rule strategy when no usable recommendation
remains.

**Decision.** Choose (c). The prompt asks for patient-friendly reasoning and excludes internal IDs/status
names. `CandidateValidator` requires a slot from the request and re-checks its live status and provider
specialty/status. `ReasoningSanitiser` replaces internal tokens, substitutes a deterministic template for
too-short text, and bounds the result to 400 characters. Confidence is clamped into `[0,1]`; it is not
rejected merely for being outside that range. When AI produces no valid candidate, `SuggestService` uses
the rule-based strategy and marks the result as degraded.

The current default gateway is `NoopLlmGateway`, which returns no model response. This is an explicit
network-free integration seam, **not a live LLM deployment**; the default strategy remains rule-based and
the test suite does not require an API key.

**Tradeoffs.** A deterministic template can sound less natural than a strong model answer, and sanitizing
may remove a legitimate abbreviation. Those costs are acceptable for a desk-facing explanation that must
not expose internal identifiers or rely on unvalidated model choices.

**Evidence:** `backend/src/main/java/com/slotmind/scheduling/ai/prompt/SchedulingPromptContext.java:19`;
`backend/src/main/java/com/slotmind/scheduling/ai/prompt/SchedulingPromptContext.java:57`;
`backend/src/main/java/com/slotmind/scheduling/ai/CandidateValidator.java:27`;
`backend/src/main/java/com/slotmind/scheduling/ai/ReasoningSanitiser.java:23`;
`backend/src/main/java/com/slotmind/scheduling/ReassignmentCandidate.java:39`;
`backend/src/main/java/com/slotmind/ai/NoopLlmGateway.java:9`;
`backend/src/main/java/com/slotmind/service/SuggestService.java:137`.

## ADR-7 - Why use the brief's HTTP paths and one error envelope?

**Context.** The coordinator UI, fallback commands, and acceptance criteria need a stable contract that can
be exercised directly without a separate API prefix or client-specific error parsing.

**Options.** (a) Add a conventional `/api` prefix and translate the brief's examples. (b) Use the paths in
the brief and return unrelated framework errors. (c) Use the brief's paths and map failures into one
structured envelope.

**Decision.** Choose (c): `/appointments`, `/providers`, `/slots`, and `/suggestions` are direct paths.
`GlobalExceptionHandler` maps conflicts to 409 and returns a consistent `{timestamp,status,code,message,path}`
error body; the dashboard surfaces the message inline for a conflict.

**Tradeoffs.** The API has no version prefix yet. The small contract is easy to demo and test; a future
breaking API should introduce an explicit versioning policy before clients proliferate.

**Evidence:** `backend/src/main/java/com/slotmind/web/AppointmentController.java:41`;
`backend/src/main/java/com/slotmind/web/ProviderController.java:32`;
`backend/src/main/java/com/slotmind/web/SlotController.java:33`;
`backend/src/main/java/com/slotmind/web/SuggestionController.java:51`;
`backend/src/main/java/com/slotmind/web/GlobalExceptionHandler.java:115`.

## ADR-8 - What happens when there is no candidate or a coordinator rejects one?

**Context.** Hiding an appointment with no eligible replacement would recreate the silent failure this
system is intended to prevent. Rejecting a proposal also does not make the original disruption disappear.

**Options.** (a) Drop the appointment from the queue. (b) Revert it to confirmed. (c) Keep the appointment
in `RESCHEDULE_PENDING`, preserve a no-option or rejected suggestion in the review lane, and let the
coordinator explicitly request another suggestion when appropriate.

**Decision.** Choose (c). A trigger-driven request with no candidate persists a pending suggestion with a
null recommended slot, zero confidence, and a call-the-patient explanation. A manual request with no
candidate returns `409 NO_CANDIDATE`. Rejecting changes the suggestion to `REJECTED` without changing the
appointment or its slots; the dashboard continues to show pending and rejected suggestions and offers
“Suggest another time”.

**Tradeoffs.** The desk must handle an escalation manually when availability is exhausted. This is visible
work rather than an apparently healthy schedule that has silently lost a patient.

**Evidence:** `backend/src/main/java/com/slotmind/service/SuggestService.java:92`;
`backend/src/main/java/com/slotmind/service/SuggestService.java:157`;
`backend/src/main/java/com/slotmind/service/SuggestService.java:165`;
`backend/src/main/java/com/slotmind/service/AcceptSuggestionService.java:73`;
`frontend/src/App.tsx:259`;
`frontend/src/components/SuggestionCard.tsx:57`;
`frontend/src/components/SuggestionCard.tsx:128`.

## Design-depth answers

1. **Two triggers, one loop:** provider-offline and slot-cancelled events converge in `RescheduleAgent` and
   `TriggerDispatcher` (ADR-4).
2. **Patient-friendly AI output:** the prompt, live candidate validation, sanitizer, and rule fallback
   protect both recommendation validity and displayed reasoning (ADR-6).
3. **No double booking on accept:** the transaction re-check plus `Slot.@Version` turns a collision into a
   rollback and a 409 (ADR-3).

## §3 - Five-minute demo script

### Before the timer

1. Start a fresh backend database: from `backend/`, run `mvn spring-boot:run`. The default server port is
   `8080`. If it is occupied, use `--server.port=8081` and update the four Vite proxy targets in
   `frontend/vite.config.ts` to `8081`.
2. In another terminal, from `frontend/`, run `npm.cmd run dev` and open `http://localhost:5173`.
3. The app has no booking form. Use the first fallback command below once to book `APT-005` on the
   specialist's open slot. The seeded demo then still has one open general-medicine slot for the collision.

### Timed walkthrough

| Time | Exact action | What to point out |
|---|---|---|
| 0:00 | Open **Rebooking command center** and the slot panel. | The seed has four confirmed visits and two open slots. The extra booking used `SLT-004`; `SLT-005` is still open. |
| 0:35 | In **Clinicians**, click **Set offline** beside **Dr. Sarah Chen**. | The PATCH returns without waiting for the worker. |
| 1:05 | Wait for the next poll (at most five seconds). | Two cards appear for John Martinez and Emily Watson, each with a `PROVIDER_OFFLINE` badge and a readable recommendation. |
| 1:45 | Read the first card's reasoning and point to its current/recommended clinician and time. | The default demo uses deterministic rules; do not describe this response as live LLM output. |
| 2:10 | Click **Accept** on John Martinez's card. | That row leaves the queue and the slot panel shows the affected slot changing from open to booked. The panel displays times, provider names, and statuses, not slot IDs. |
| 2:50 | Click **Accept** on Emily Watson's card. | `SLT-005` is already booked: the API returns 409, an inline message appears, and Emily's row remains. |
| 3:35 | Run the second fallback command below to cancel `SLT-003`; wait for polling. | The cancelled-slot event uses the same loop. With the remaining candidates ineligible, the card explicitly asks the coordinator to call the patient. |
| 4:30 | Show the `mvn test` result and this ADR's decision/evidence sections. | The backend suite is green without an LLM key or network dependency. |

### Two fallback `curl` commands

Use `curl.exe` in Windows PowerShell (or `curl` in a POSIX shell). Run the booking command before the
walkthrough; run the cancellation command at 3:35.

```powershell
curl.exe -sS -X POST "http://localhost:8080/appointments" -H "Content-Type: application/json" -d '{"patientName":"Taylor Reed","appointmentType":"ROUTINE","providerId":"PRV-002","slotId":"SLT-004"}'
```

```powershell
curl.exe -sS -X PATCH "http://localhost:8080/slots/SLT-003/status" -H "Content-Type: application/json" -d '{"status":"CANCELLED"}'
```

## Explicit exclusions and next steps

The exclusions are listed in ADR-5. The next engineering priorities are:

1. Replace read-then-write suggestion ID allocation with a database sequence/identity mechanism. The
   dispatcher currently retries an ID collision up to three times, but a sequence would remove the
   read-then-write race and retry path (`backend/src/main/java/com/slotmind/service/SuggestService.java:200`;
   `backend/src/main/java/com/slotmind/agent/TriggerDispatcher.java:49`).
2. Add a transactional outbox and delivery monitoring before depending on background work in production.
3. Add a real `LlmGateway` only with secret management, request timeouts, rate/cost controls, and
   operational fallback telemetry.
4. Evaluate PostgreSQL migrations and a partial unique constraint as a database-level defense in depth.
5. Add authentication/authorization before exposing patient data outside a trusted local clinic network.
6. Deliver Sprint 2/3 product scope only after the core flow has production observability and support.

## Verification and submission

`mvn test` was run from `backend/` on 2026-12-09: **123 tests, 0 failures, 0 errors**. The project includes
an application-context test for booting without an LLM key or network. The public GitHub repository was
confirmed accessible on the same date.
