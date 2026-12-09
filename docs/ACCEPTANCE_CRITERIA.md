# SlotMind — Acceptance Criteria

> Source of truth: `slotmind-brief` (Tasks tab, Addendum A seed, ADR Guide, Design Depth).
> Written so that **each criterion becomes a test before it becomes code**.

## Conventions

| Field | Meaning |
|---|---|
| `AC-<AREA>-<nn>` | Stable ID. Put it in the test name: `@DisplayName("AC-DOM-06 booking a BOOKED slot is rejected")`. |
| **Pri** | `P0` demo-critical (24 total) · `P1` graded edge case · `P2` bonus/ceiling. |
| **Trace** | `T-n` = brief task · `D-n` = decision recorded in `ADR_DECISIONS.md`. |
| Done rule | A criterion is done only when (a) a *failing* test existed first, (b) it passes, (c) the test name contains the AC ID. |

Areas: `FND` foundation · `DOM` domain model & booking · `API` HTTP contract · `ENG` scheduling engine ·
`AI` AI strategy · `AGT` agentic loop · `CONC` accept/reject + concurrency · `UI` front desk · `ADR` documentation.

Test-data rule: the **production seed is Addendum A verbatim**. Anything else (extra providers, extra open
slots, past slots) is created by a test fixture builder so production/demo data is never polluted.

---

## FND — Foundation

| ID | Criterion (oracle) | Pri | Trace |
|---|---|---|---|
| AC-FND-01 | `mvn test` runs green on a clean checkout with **no LLM API key and no network**; the app boots and every endpoint answers. | P0 | T-1 |
| AC-FND-02 | On startup H2 contains exactly 5 providers, 6 slots, 4 appointments matching Addendum A rows field-for-field, and all seed `start_time` values are in the future relative to boot time. | P0 | T-1 |
| AC-FND-03 | All six brief endpoints exist at the brief's paths (`/appointments`, `/appointments?status=`, `/providers/{id}/status`, `/slots/{id}/status`, `/appointments/{id}/suggest`, `/suggestions/{id}`) with no `/api` prefix. | P0 | T-1 · D-1 |
| AC-FND-04 | Every error response uses one envelope: `{ "timestamp", "status", "code", "message", "path" }` with a machine-readable `code`. | P1 | T-1 |
| AC-FND-05 | CORS allows `http://localhost:5173` (and `:4200`) for `GET,POST,PATCH,OPTIONS`. | P1 | T-5 |
| AC-FND-06 | The `TaskExecutor` used by the agentic loop is an injected bean, so tests can swap it for a synchronous one. | P0 | T-4 · D-8 |

## DOM — Domain model, state machines, booking

| ID | Criterion (oracle) | Pri | Trace |
|---|---|---|---|
| AC-DOM-01 | `Appointment` status transitions allow exactly `CONFIRMED→RESCHEDULE_PENDING→RESCHEDULED→COMPLETED` plus `CONFIRMED→COMPLETED`. | P1 | T-1 |
| AC-DOM-02 | `Slot` transitions allow `OPEN→BOOKED`, `BOOKED→OPEN`, `OPEN→CANCELLED`, `BOOKED→CANCELLED`. | P1 | T-1 |
| AC-DOM-03 | `Provider` transitions allow `AVAILABLE→BUSY→AVAILABLE`, `AVAILABLE/BUSY→OFFLINE`, `OFFLINE→AVAILABLE`. | P1 | T-1 |
| AC-DOM-04 | `RescheduleSuggestion` transitions allow `PENDING→ACCEPTED`, `PENDING→REJECTED`, `PENDING→SUPERSEDED`; `ACCEPTED/REJECTED/SUPERSEDED` are terminal. | P1 | T-1 · D-7 |
| AC-DOM-05 | Any illegal transition throws `IllegalStateTransition` (409) and leaves the entity unchanged. | P1 | T-1 |
| AC-DOM-06 | Booking onto a `BOOKED` slot returns 409 `SLOT_NOT_AVAILABLE`; no appointment row is created. | P0 | T-1 |
| AC-DOM-07 | Booking onto a `CANCELLED` slot returns 409 `SLOT_NOT_AVAILABLE`. | P1 | T-1 |
| AC-DOM-08 | Booking with an `OFFLINE` provider returns 409 `PROVIDER_OFFLINE`. | P1 | T-1 · D-9 |
| AC-DOM-09 | Booking with a slot that does not belong to the requested provider returns 400 `SLOT_PROVIDER_MISMATCH`. | P1 | T-1 |
| AC-DOM-10 | A successful booking creates the appointment `CONFIRMED`, flips the slot to `BOOKED`, and both commits are in one transaction. | P0 | T-1 |
| AC-DOM-11 | `Slot` carries `@Version`; two concurrent `slotRepository.save` of the same slot make the second throw `OptimisticLockingFailureException`. | P0 | T-1 · D-3 |
| AC-DOM-12 | `GET /appointments?status=RESCHEDULE_PENDING` filters by status; optional `providerId` and `type` filters compose with it. | P0 | T-1 · T-5 |
| AC-DOM-13 | `POST /appointments` rejects a blank patient name and a null/unknown appointment type (400 `VALIDATION_FAILED`). | P1 | T-1 |
| AC-DOM-14 | `RescheduleSuggestion` persists `appointmentId, recommendedSlotId (nullable), alternateProviderId (nullable), confidence, reasoning, status, triggerReason, strategyUsed, createdAt`. | P0 | T-1 |
| AC-DOM-15 | `confidence` is always in `[0.0, 1.0]`; a strategy returning 1.7 or -1 is clamped, never persisted raw. | P1 | T-3 · D-6 |

## API — HTTP contract details

| ID | Criterion (oracle) | Pri | Trace |
|---|---|---|---|
| AC-API-01 | `PATCH /providers/{id}/status` with an unknown id returns 404 `PROVIDER_NOT_FOUND`. | P1 | T-1 |
| AC-API-02 | `PATCH /providers/{id}/status` body is validated against the `ProviderStatus` enum; anything else returns 400. | P1 | T-1 |
| AC-API-03 | `PATCH /suggestions/{id}` accepts only `ACCEPTED` or `REJECTED`; `PENDING` returns 400. | P1 | T-1 |
| AC-API-04 | `GET /suggestions?status=PENDING` returns suggestions ordered by `createdAt ASC` so the desk works oldest-first. | P1 | T-5 |
| AC-API-05 | `GET /providers` and `GET /slots` (optional `?status=`, `?providerId=`) feed the two UI panels. | P0 | T-5 |
| AC-API-06 | Responses never expose JPA entities directly; DTOs are used and linked entities render as ids only (no lazy-load explosion, no cycles). | P1 | T-1 |

## ENG — Pluggable scheduling engine (T-2)

| ID | Criterion (oracle) | Pri | Trace |
|---|---|---|---|
| AC-ENG-01 | The contract is `List<ReassignmentCandidate> recommend(RescheduleRequest)`, where the request carries: appointment snapshot (id, patient, type/urgency, duration, current provider, current slot), `triggerReason`, the ordered candidate-slot list with provider info, and the provider roster. **The HTTP path and the async loop call the identical contract.** | P0 | T-2 |
| AC-ENG-02 | Rule-based: when the appointment's own provider has an `OPEN` slot, the **earliest** such slot ranks first, `sameProvider = true`, `confidence = 0.90`. | P0 | T-2 |
| AC-ENG-03 | Rule-based: when the own provider has no `OPEN` slot, the earliest `OPEN` slot of another provider **with the same specialty** ranks first, `alternateProvider = true`, `confidence = 0.75`, and its reasoning names the provider change. | P0 | T-2 |
| AC-ENG-04 | When no candidate matches provider or specialty, the strategy returns an **empty list** — not `null`, not an exception. | P0 | T-2 |
| AC-ENG-05 | Candidates exclude: `BOOKED`, `CANCELLED`, start time `<= now`, the appointment's own current slot, and slots whose `durationMinutes` is shorter than the appointment's duration. | P0 | T-2 · D-2 |
| AC-ENG-06 | Candidates exclude providers whose status is `OFFLINE`; `BUSY` providers remain valid candidates. | P1 | T-2 |
| AC-ENG-07 | Ordering is fully deterministic: `confidence DESC, startTime ASC, slotId ASC`. Two calls with equal input return an identical list (no `HashSet` iteration leakage). | P1 | T-2 |
| AC-ENG-08 | The rule-based strategy returns up to **3** ranked alternatives, each a distinct slot. | P1 | T-2 |
| AC-ENG-09 | `StrategyRegistry` resolves `StrategyType → bean`; if a configured type has no bean, startup fails with a message naming the missing type (never a lazy `NullPointerException` at request time). | P1 | T-2 · D-2 |
| AC-ENG-10 | Changing `slotmind.scheduling.strategy` between `RULE_BASED` and `AI` changes which strategy handles the request, proven with a verifying fake — no code change at call sites. | P0 | T-2 |
| AC-ENG-11 | Strategies are stateless, thread-safe and perform **no** repository access or transaction work; a strategy test runs with a hand-built `RescheduleRequest` and **no Spring context**. | P0 | T-2 · D-2 |
| AC-ENG-12 | Adding a third strategy (`RoomConstraintStrategy`) needs exactly: one class implementing the contract, one enum value, one config key — proven by a test that registers an anonymous third strategy through the registry and sees it selected. | P1 | T-2 · D-2 |

## AI — AI scheduling strategy (T-3)

| ID | Criterion (oracle) | Pri | Trace |
|---|---|---|---|
| AC-AI-01 | The prompt contains: patient and appointment type/urgency, current slot time + provider, trigger reason, the candidate slots with ISO start times and durations, and the provider roster with specialties and statuses. | P0 | T-3 |
| AC-AI-02 | **Two distinct prompts**: the provider-offline prompt instructs the model that an alternate provider is acceptable; the slot-cancelled prompt instructs it to keep the same provider when possible. A test asserts each prompt carries its own instruction text. | P0 | T-3 |
| AC-AI-03 | The response contract `{slotId, alternateProviderId, confidence, reasoning}` is parsed from raw text, tolerating ```json fences and surrounding prose. | P0 | T-3 |
| AC-AI-04 | A returned `slotId` that does not exist, or is not in the candidate list, is rejected. | P0 | T-3 |
| AC-AI-05 | A returned `slotId` whose slot is no longer `OPEN` (re-checked against the DB at validation time) is rejected. | P0 | T-3 |
| AC-AI-06 | A returned `alternateProviderId` that is unknown, `OFFLINE`, or of a non-matching specialty is rejected. | P1 | T-3 |
| AC-AI-07 | Malformed JSON, missing fields, or a confidence outside `[0,1]` never throws to the caller: the candidate is rejected (or clamped) and logged with the raw response truncated. | P1 | T-3 |
| AC-AI-08 | A gateway timeout / 5xx / `IOException` is caught, logged once, and yields no candidate. | P0 | T-3 |
| AC-AI-09 | Reasoning is non-blank, 40–400 characters, contains **no** raw ids (`SLT-`, `PRV-`, `APT-`) and no internal enum names (`PROVIDER_OFFLINE`, `RESCHEDULE_PENDING`). Violations are sanitised before persisting. | P0 | T-3 · Design Depth AGT-2 |
| AC-AI-10 | With **no API key configured**, `AiSchedulingStrategy` is present but returns no candidates, the app still boots, and the orchestration falls back to rule-based. | P0 | T-3 · D-6 |
| AC-AI-11 | *(bonus)* `POST /appointments/{id}/suggest/stream` responds `text/event-stream`, emits reasoning events, and completes the stream — verified with MockMvc async dispatch. | P2 | T-3 |

## AGT — Agentic re-schedule loop (T-4)

| ID | Criterion (oracle) | Pri | Trace |
|---|---|---|---|
| AC-AGT-01 | `PATCH /providers/{id}/status {OFFLINE}` returns in **< 250 ms** and completes before any suggestion exists; suggestions appear afterwards (Awaitility ≤ 2 s). | P0 | T-4 · D-8 |
| AC-AGT-02 | Only appointments of that provider in status `CONFIRMED` are affected; `RESCHEDULE_PENDING`, `RESCHEDULED` and `COMPLETED` are untouched. | P0 | T-4 |
| AC-AGT-03 | Each affected appointment becomes `RESCHEDULE_PENDING` in the same unit of work that persists its suggestion. | P0 | T-4 |
| AC-AGT-04 | Every suggestion created by the offline trigger carries `triggerReason = PROVIDER_OFFLINE`. | P0 | T-4 |
| AC-AGT-05 | Changing a provider to `BUSY` (or `AVAILABLE`) triggers **nothing**; only `OFFLINE` does. | P1 | T-4 · D-10 |
| AC-AGT-06 | `PATCH /slots/{id}/status {CANCELLED}` creates exactly one suggestion for the appointment on that slot, with `triggerReason = SLOT_CANCELLED`; cancelling an `OPEN` (unbooked) slot creates none. | P0 | T-4 |
| AC-AGT-07 | A second trigger with the **same** `triggerReason` while a `PENDING` suggestion exists creates **no** new suggestion for that appointment. | P0 | T-4 |
| AC-AGT-08 | A trigger with a **different** `triggerReason` **may** add a second `PENDING` suggestion for the same appointment (both are visible to the desk). | P1 | T-4 · D-4 |
| AC-AGT-09 | When the configured strategy is `AI` and the LLM yields nothing usable, a suggestion is still persisted using the rule-based result, with `strategyUsed = RULE_BASED` and `degraded = true`. | P0 | T-4 · T-3 |
| AC-AGT-10 | When there is no candidate slot, a `PENDING` **no-option** suggestion is persisted (`recommendedSlotId = null`, `confidence = 0.0`, escalation reasoning in plain English) and the appointment still moves to `RESCHEDULE_PENDING`. Nothing fails silently. | P0 | T-4 · D-5 |
| AC-AGT-11 | Handlers run on `AFTER_COMMIT`: if the status change rolls back, no suggestion is created and the provider keeps its previous status. | P0 | T-4 · D-8 |
| AC-AGT-12 | A failure while processing one appointment is caught and logged with the appointment id; the remaining appointments still get suggestions, and the HTTP request is unaffected. | P1 | T-4 |
| AC-AGT-13 | `POST /appointments/{id}/suggest` uses the **same** `SchedulingStrategy` contract as the loop, records `triggerReason = INITIAL`, and returns 201 with the created suggestion(s). | P0 | T-4 · T-2 |
| AC-AGT-14 | A `PATCH` for an unknown provider/slot returns 404 and triggers nothing. | P1 | T-4 |

## CONC — Accept, reject, atomicity, concurrency

| ID | Criterion (oracle) | Pri | Trace |
|---|---|---|---|
| AC-CONC-01 | Accepting performs, in **one transaction**: appointment → `RESCHEDULED` pointing at the new slot, **old slot → `OPEN`**, **new slot → `BOOKED`**, suggestion → `ACCEPTED`. | P0 | T-1 · T-6 |
| AC-CONC-02 | Two `PENDING` suggestions for two different appointments pointing at the **same** slot: the first accept succeeds (200), the second returns 409 `SLOT_ALREADY_BOOKED` and the slot holds exactly one live appointment. | P0 | T-1 · AGT-3 · D-3 |
| AC-CONC-03 | Accepting when the target slot is no longer `OPEN` (booked by someone else after the suggestion was made) returns 409 `SLOT_ALREADY_BOOKED` and changes nothing. | P0 | T-1 · D-3 |
| AC-CONC-04 | Accepting a suggestion that is not `PENDING` returns 409 `SUGGESTION_NOT_PENDING`; the suggestion keeps its existing status. | P1 | T-1 |
| AC-CONC-05 | Accepting a suggestion whose appointment is not in `RESCHEDULE_PENDING` returns 409 `APPOINTMENT_NOT_PENDING`. | P1 | T-1 |
| AC-CONC-06 | On a successful accept, every *other* `PENDING` suggestion for that appointment becomes `SUPERSEDED`. | P1 | T-1 · D-7 |
| AC-CONC-07 | Rejecting sets the suggestion `REJECTED`, leaves the appointment in `RESCHEDULE_PENDING`, and touches no slot. | P0 | T-1 |
| AC-CONC-08 | Any exception raised mid-accept rolls back **all four** mutations (asserted by re-reading from a fresh transaction). | P0 | T-1 |
| AC-CONC-09 | With two concurrent threads accepting colliding suggestions, exactly one succeeds; no `BOOKED` slot is referenced by two live appointments afterwards. | P0 | AGT-3 · D-3 |
| AC-CONC-10 | Accepting a **no-option** suggestion returns 409 `NOTHING_TO_ACCEPT` and leaves it `PENDING`. | P1 | D-5 |
| AC-CONC-11 | `PATCH /suggestions/{id}` with `status=PENDING` returns 400 (only `ACCEPTED`/`REJECTED` are client-settable). | P1 | T-1 |
| AC-CONC-12 | Accepting twice with the same id is not idempotent-by-accident: the second call returns 409, never a second slot mutation. | P1 | T-1 |

## UI — Front-desk interface (T-5, floor = 12 pts)

| ID | Criterion (oracle) | Pri | Trace |
|---|---|---|---|
| AC-UI-01 | The pending lane lists every `RESCHEDULE_PENDING` appointment with its inline suggestion: patient name, appointment type, current time, recommended time, recommended provider, confidence and full reasoning text. | P0 | T-5 |
| AC-UI-02 | Each row carries a badge identifying `PROVIDER_OFFLINE`, `SLOT_CANCELLED` or manual (`INITIAL`), visually distinct. | P0 | T-5 |
| AC-UI-03 | Accepting removes/moves the row and refreshes slot statuses so the freed slot and the booked slot are both visible without a manual reload. | P0 | T-5 |
| AC-UI-04 | Rejecting marks the row rejected and leaves the appointment visible as still needing attention. | P0 | T-5 |
| AC-UI-05 | A 409 on accept renders an inline error on that row, keeps the row, and does **not** claim success. | P0 | T-5 · D-3 |
| AC-UI-06 | The dashboard polls on an interval (≤ 10 s) so new suggestions appear without user action, and repeated polls never duplicate rows (keyed by suggestion id). | P0 | T-5 |
| AC-UI-07 | Loading, error (with retry) and empty ("no affected appointments") states all exist and are reachable in a test. | P0 | T-5 |
| AC-UI-08 | The provider panel lists providers with status and lets the coordinator set a provider `OFFLINE` from the UI. | P0 | T-5 |
| AC-UI-09 | A `no-option` suggestion renders as an escalation card ("call the patient — no availability") instead of an empty slot. | P0 | T-5 · D-5 |
| AC-UI-10 | Confidence is readable as text (e.g. "92% confident" + amber flag under 60%), and every control has an accessible name. | P1 | T-5 |
| AC-UI-11 | *(ceiling)* Slot calendar/day view showing booked, open and cancelled slots. | P2 | T-5 |
| AC-UI-12 | *(ceiling)* Appointment type colour coding, provider load view, waitlist panel. | P2 | T-5 |

## ADR — Documentation and walkthrough (T-6, 20 pts)

| ID | Criterion (oracle) | Pri | Trace |
|---|---|---|---|
| AC-ADR-01 | `ADR.md` answers all five ADR-guide questions, each in `Context → Options → Decision → Tradeoffs` form. | P0 | T-6 |
| AC-ADR-02 | Every ADR section cites at least one real `file:line` in the repo (no orphan claims). | P0 | T-6 |
| AC-ADR-03 | The three design-depth questions are answered: two triggers/one loop, patient-friendly AI output, no double-booking on accept. | P0 | T-6 |
| AC-ADR-04 | Explicit "extensibility and exclusions" section names where `RoomConstraintStrategy` plugs in and lists what was deferred to sprint 2/3. | P0 | T-6 |
| AC-ADR-05 | A freshly cloned copy of the public repo passes `mvn test` with no configuration and no API key. | P0 | T-6 |
| AC-ADR-06 | The 5-minute demo covers: book → offline → suggestion appears → accept → slot states change → second accept 409. | P0 | T-6 |

## Priorities at a glance

| Priority | Count | Meaning |
|---|---|---|
| **P0** | 56 | Must be green before you record the demo. Many are one-assertion tests; the *expensive* P0s are AC-ENG-05, AC-AGT-01, AC-CONC-09 and AC-UI-06. |
| **P1** | 35 | Graded edge cases; each is 1–5 minutes of TDD. |
| **P2** | 3 | Bonus/ceiling; only after everything else is green. |
