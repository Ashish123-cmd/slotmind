# SlotMind — Pre-made decisions (feeds `ADR.md`, T-6, 20 pts)

Two sections:

1. **D-1…D-10 — the ambiguities the brief leaves open.** Decide all ten *before* coding, or you will hit them at minute 180 with no time to think.
2. **ADR-1…ADR-8 — the eight questions the judges will ask**, pre-written in `Context → Options → Decision → Tradeoffs` so you only have to attach real file/line pointers at the end.

---

## Part 1 — Ambiguity decisions

| # | Question the brief leaves open | Decision | Why |
|---|---|---|---|
| D-1 | Endpoint paths: brief-verbatim (`/appointments`) or REST-conventional (`/api/appointments`)? | **Brief-verbatim.** No `/api` prefix. Vite proxy maps `/appointments`, `/providers`, `/slots`, `/suggestions` to `:8080`. | A grader pasting the brief's `curl` must not get a 404. AC-FND-03. |
| D-2 | Where does scheduling logic live — service or domain? | **Orchestration in a service (`SuggestService`), candidate filtering + ordering in a pure, dependency-free domain object (`CandidateSlots`)**. Strategies never touch the DB. | Testable without Spring; the domain boundary is where "can this slot take this appointment?" is answered once, not per strategy. ADR-1. |
| D-3 | How is "no double-booking" actually enforced? | **`Slot.@Version` optimistic lock + `status == OPEN` re-check inside the accept transaction**, mapped to 409 `SLOT_ALREADY_BOOKED`. Postgres-only partial unique index documented as belt-and-braces. | Zero infrastructure, provable in a 2-thread test, and it survives two JVMs/coordinators. ADR-3. |
| D-4 | Two appointments, one open slot (the Addendum A situation) — does the engine allocate exclusively? | **No. Contention is allowed and expected.** Both suggestions may point at `SLT-005`; accept is the single source of truth. The UI shows a "1 open slot, 2 candidates" hint. | Design Depth AGT-3 explicitly describes "two staff accept suggestions for the same slot", so suggestions *may* collide by design. Allocating exclusively at suggestion time would hide the race instead of solving it. |
| D-5 | No candidate slot at all (PRV-003 PEDIATRIC offline) — silence or escalation? | **Never silent.** Persist a `PENDING` `no-option` suggestion: `recommendedSlotId = null`, `confidence = 0.0`, reasoning "…no clinician in this specialty has availability today; please call the patient to rebook manually." UI renders it in a red "needs manual outreach" lane. | The brief's whole premise is "it fails silently when the clinic is busy". A blank screen would repeat that bug. AC-AGT-10. |
| D-6 | `confidence` semantics across strategies. | `double` in `[0,1]`, clamped at the boundary. Rule-based is computed, not invented: `0.9` same-provider-nearest, minus `0.15` per degraded step (specialty fallback, contention, duration tightness); AI supplies its own and it is clamped. `confidence < 0.6` ⇒ UI shows an amber "verify with patient" flag. | Makes rule-based and AI outputs directly comparable in the same list. AC-DOM-15. |
| D-7 | What closes *other* pending suggestions for the same appointment when one is accepted? | New terminal status **`SUPERSEDED`** (system closure), distinct from a human `REJECTED`. | `PENDING→ACCEPTED|REJECTED` stays intact per the brief; `SUPERSEDED` is an additive extension that keeps the audit trail honest. AC-DOM-04, AC-CONC-06. |
| D-8 | Two triggers, one loop or two? | **One `RescheduleAgent` with a shared handler; two thin `@TransactionalEventListener(AFTER_COMMIT)` methods that each describe a `TriggerContext(triggerReason, affectedAppointmentIds)` and hand it to the same async path — the ids themselves are resolved on the worker, so the request thread does no post-commit JPA work.** | Design Depth AGT-1. Offline fans out (N appointments), cancelled is N=1, so the per-appointment work is identical; only the prompt differs (D-10). AFTER_COMMIT prevents the worker reading uncommitted state. AC-AGT-11, AC-AGT-01. |
| D-9 | Booking with an `OFFLINE` provider — allowed or not? | **Rejected (409 `PROVIDER_OFFLINE`).** | Booking a patient onto a clinician who is out creates the exact problem the product exists to solve. |
| D-10 | `BUSY` vs `OFFLINE`. | Only `OFFLINE` triggers the loop. `BUSY` is normal in-clinic load. | Seed has 3 `BUSY` providers — a false positive here would make every demo noisy. AC-AGT-05. |

### Open decision you must make yourself (30 seconds, write it down)

**Reject outcome.** A `REJECTED` suggestion leaves the appointment in `RESCHEDULE_PENDING` with **no pending
suggestion** — the desk can press "Suggest again" (`POST /appointments/{id}/suggest`). Recommended because the
alternative (revert to `CONFIRMED`) lies about reality: the provider is still offline. Record whichever you pick.

---

## Part 2 — The eight ADR answers (T-6)

### ADR-1 · Where does scheduling logic live?
**Context.** Two kinds of logic hide under one word: *orchestration* (load the appointment, pick a strategy,
persist a suggestion) and *decision* (which slot suits this appointment). Mixing them makes strategies untestable
and lets two strategies disagree about what a valid slot is.

**Options.** (a) Fat service with `if/else` per strategy. (b) Anemic entities + a service doing everything.
(c) Orchestration in `SuggestService`, decision in a pure domain object (`CandidateSlots`) + strategy beans.

**Decision.** (c). `CandidateSlots` owns the boundary rule — *a slot may host this appointment only if it is OPEN,
starts in the future, is not the current slot, fits the duration, and its provider is not OFFLINE*. Strategies
choose **among already-valid candidates** and never touch the database. Booking conflicts are additionally
prevented at the persistence boundary by `Slot.@Version` (ADR-3).

**Tradeoffs.** More classes, and a `RescheduleRequest` mapping per strategy. In exchange each strategy is a pure
function testable in milliseconds, and "is this slot valid?" is answered in exactly one place — which is what makes
the sprint-2 room-constraint strategy a one-class change.

**Pointers:** `scheduling/CandidateSlots.java`, `scheduling/SchedulingStrategy.java`, `service/SuggestService.java`.

### ADR-2 · How is the strategy switched at runtime?
**Context.** Config must select the strategy, and **both** the HTTP path and the async loop must obey it. A
`switch (config)` inside a service needs editing for every new strategy; `@Qualifier` alone pins one bean at
startup with no registry to audit.

**Options.** (a) `if/else` on a config string. (b) One `@Qualifier`-injected bean. (c) `Map<StrategyType,
SchedulingStrategy>` built by Spring from the beans, wrapped in a `StrategyRegistry`, resolved per call from
`SchedulingProperties`.

**Decision.** (c). Spring injects `List<SchedulingStrategy>`; the registry indexes by `strategy.type()` and fails
**at startup** on a duplicate or a missing configured type — never a request-time NPE. `SuggestService` asks the
registry for `properties.getStrategy()` on every invocation, so a config change (or a per-test override)
immediately applies to both callers.

**Tradeoffs.** One extra indirection and a `StrategyType` enum to maintain. Duplicate/unknown types become startup
errors instead of silent fallbacks — exactly what you want in a 5-hour build where a silent fallback would look
like "AI works".

**Pointers:** `scheduling/registry/StrategyRegistry.java`, `config/SchedulingProperties.java`, `application.yml`.

### ADR-3 · How is accept transactional and double-book-proof?
**Context.** Accept mutates four things: appointment status + slot, old slot, new slot, suggestion status. Two
coordinators can accept *different* suggestions that name the *same* slot — Design Depth AGT-3 says so explicitly.

**Options.** (a) Read-check-write with no locking. (b) `synchronized` / single-threaded executor.
(c) Pessimistic `SELECT … FOR UPDATE`. (d) Optimistic `@Version` on `Slot` + re-validating `status == OPEN`
inside the transaction.

**Decision.** (d), keeping (a) as a fast pre-flight check. The transaction loads the target slot, asserts `OPEN`,
sets `BOOKED`, sets the old slot `OPEN`, moves the appointment to `RESCHEDULED`, accepts the suggestion and
supersedes its siblings. On commit, Hibernate's version bump makes any concurrent accept of the same slot throw
`ObjectOptimisticLockingFailureException`, mapped to **409 `SLOT_ALREADY_BOOKED`**. The losing suggestion stays
`PENDING` so the desk can retry against fresh data. No JVM-level locks, so the guarantee also holds across
instances. A partial unique index (`CREATE UNIQUE INDEX … WHERE status IN ('CONFIRMED','RESCHEDULE_PENDING')`) is
documented as the Postgres belt-and-braces option, deliberately not implemented in this sprint.

**Tradeoffs.** Optimistic contention requires a friendly 409 instead of a queue (we chose honest + demoable).
Under heavy contention a coordinator sees a conflict message — which is the *correct* product behaviour.

**Pointers:** `domain/model/Slot.java` (`@Version`), `service/AcceptSuggestionService.java`,
`web/GlobalExceptionHandler.java`.

### ADR-4 · One loop or two for the two triggers?
**Context.** Provider `OFFLINE` fans out to N appointments; slot `CANCELLED` affects exactly one. Both must produce
suggestions asynchronously, both must dedupe, both must degrade on AI failure.

**Options.** (a) Two separate handlers. (b) One generic handler keyed only on ids. (c) One `RescheduleAgent` with a
shared per-appointment pipeline, fed by two thin `@TransactionalEventListener` methods that each describe a
`TriggerContext(triggerReason, appointmentIds)`.

**Decision.** (c). The *per-appointment work is identical* — the shared method says so in a comment — and only the
prompt differs, which is a strategy concern, not a loop concern. `AFTER_COMMIT` listeners guarantee the worker never
reads a rolled-back status change; the fan-out runs on an injected `TaskExecutor` so endpoints return immediately, and
the listener passes the affected-appointment query to that worker as a supplier, so the committing thread performs no
JPA work inside its own after-commit callback; each appointment is wrapped in its own try/catch so one failure cannot
abort the batch; duplicates are suppressed by `existsByAppointmentIdAndTriggerReasonAndStatus(id, reason, PENDING)`.

**Tradeoffs.** A rollback means "the loop never runs and nobody is told" — acceptable, because the status change
failed too, so no suggestion is expected. A hard crash between commit and dispatch loses the work (no outbox yet);
recorded as a known limitation and the first thing an outbox pattern would fix.

**Pointers:** `agent/RescheduleAgent.java`, `event/*.java`, `config/AsyncConfig.java`.

### ADR-5 · Extensibility, and what was deliberately excluded
**Context.** Sprint 2 adds rooms and equipment, patient time-of-day preference, variable duration by type and a
provider daily cap. Sprint 3 adds waitlist auto-fill, notifications, multi-clinic routing and a patient portal.
The question is where these *will* plug in, so the answer is a design statement, not an apology.

**Options.** (a) Build the room model now "just in case". (b) Ignore it. (c) Leave one deliberate seam per future
concern and name it in the ADR.

**Decision.** (c).
* **Room/equipment** → a new `RoomConstraintStrategy implements SchedulingStrategy` (`type() = ROOM_AWARE`) that
  filters the incoming candidate list before ranking. It needs **one class, one enum value, one config key**
  (proved by AC-ENG-12). No existing class changes, because candidate filtering is already centralised in
  `CandidateSlots` and strategies are looked up through the registry.
* **Variable duration / provider cap** → belong inside `CandidateSlots`, the single place that answers "may this
  slot host this appointment?".
* **Patient preference** → an additional input on `RescheduleRequest`; strategies that ignore it stay valid because
  it is nullable.
* **Waitlist / notifications** → hang off the existing `AFTER_COMMIT` event fan-out; today it dispatches to the
  agent, tomorrow to a notifier as well.
* **Multi-clinic** → the clinic becomes a field on Provider/Slot and a filter on candidate loading; the loop is
  already id-based, so it does not care.

**Explicitly excluded from this sprint** (and why): authentication and roles (single trusted intranet user), the
outbox/guaranteed-delivery pattern (a crash between commit and dispatch loses one batch — recorded, not hidden),
pagination (seed is 4 rows), and any real LLM cost control beyond a timeout.

**Tradeoffs.** Deliberate seams cost a few extra enums and nullable fields now. Over-building rooms would have cost
points on tasks that *are* graded, which is the worse trade in a 5-hour sprint.

**Pointers:** `scheduling/SchedulingStrategy.java`, `scheduling/CandidateSlots.java`, `event/`.

### ADR-6 · Making the AI output safe to read to a patient (Design Depth AGT-2)
**Context.** The reasoning string is not for developers: a coordinator reads it out loud while the patient is on the
phone. An LLM left to its own devices writes "Reassigning APT-001 from SLT-001 under PROVIDER_OFFLINE", which is
worse than no explanation at all.

**Options.** (a) Show the raw model output. (b) Ask politely in the prompt. (c) Ask in the prompt **and** enforce
with a sanitiser + template fallback.

**Decision.** (c). The prompt requires one or two sentences in plain English, addressed to the patient, naming the
clinician and the time, and forbidding ids and status names. On the way in, a `ReasoningSanitiser` replaces id-like
tokens (`PRV-…`, `SLT-…`, `APT-…`) and enum names, enforces 40–400 characters, and — if the result is still
unusable — substitutes a deterministic template:

> "Dr. Verma can see you at 3:15 pm today instead. They are also a GP, so you'll get the same kind of care."

The rule-based strategy uses the same template family, so both strategies produce comparable sentences and the UI
never has to special-case either.

**Tradeoffs.** A template can read slightly more mechanical than good model prose; that is the acceptable price for
guaranteeing nothing embarrassing is ever displayed. Sanitising can also strip a legitimate abbreviation — bounded
by the fixed id prefixes we control.

**Pointers:** `scheduling/ai/ReasoningSanitiser.java`, `scheduling/ai/prompt/*.java`,
`scheduling/rule/RuleBasedSchedulingStrategy.java`.

> The eight Design/ADR questions map onto these sections as: ADR-1 (where logic lives), ADR-2 (strategy switch),
> ADR-3 (transactional accept + AGT-3), ADR-4 (loop decoupling + AGT-1), ADR-5 (extensibility/exclusions),
> ADR-6 (patient-friendly output + AGT-2).

---

## §3 — The 5-minute demo script (rehearse this verbatim)

**Before you start:** backend running with `slotmind.scheduling.strategy=RULE_BASED`, frontend on `:5173`,
fresh database. Terminal open in a second window for the `curl` fallback.

| Step | Do this | Say this |
|---|---|---|
| 1 (0:00) | Open the front desk | "Four confirmed appointments today, two open slots in the whole clinic. This is the situation the coordinator faces when someone calls in sick." |
| 2 (0:40) | Click **Dr. Sarah Chen → Set offline** | "One click. No phone calls yet. The endpoint returns immediately — re-scheduling is asynchronous." |
| 3 (1:10) | Pending lane fills with 2 cards | "Two patients were affected and both already have a recommendation with a confidence and a sentence I can read to them out loud." |
| 4 (1:50) | Read one reasoning out loud | "That's the AI-facing output. It names a clinician and a time, no ids, no jargon." |
| 5 (2:20) | Point at the badge | "The badge tells me *why* this exists — provider offline, not a manual request." |
| 6 (2:40) | Click **Accept** on the first card | "Accept is one transaction: the appointment moves, the old slot is freed, the new slot is booked. Look at the slot panel — both changed at once." |
| 7 (3:20) | Click **Accept** on the second card | "And here is the problem the brief is really about: that slot is gone. 409, no double-booking, and the card stays so I can retry." |
| 8 (4:00) | `curl` cancel `SLT-003` | "Same pipeline, different trigger — a room goes down instead of a clinician." |
| 9 (4:30) | Unset the API key, re-trigger (or show the test log) | "No LLM key at all and the system still produces suggestions — degraded, flagged, never silent." |
| 10 (4:50) | Show `ADR.md` heading, then `mvn test` summary | "Nine ADRs, and the whole suite is green from a fresh clone with no configuration." |

**Fallback `curl` commands** (keep them typed, not pasted, so a typo doesn't eat your demo time):

```bash
curl -X PATCH localhost:8080/providers/PRV-001/status -H "Content-Type: application/json" -d '{"status":"OFFLINE"}'
curl -X PATCH localhost:8080/slots/SLT-003/status     -H "Content-Type: application/json" -d '{"status":"CANCELLED"}'
curl "localhost:8080/suggestions?status=PENDING"
```

**If a judge interrupts with "what if the AI is wrong?"** → open `CandidateValidator` and show
`AC-AI-04…07`: hallucinated slot, booked slot, offline alternate provider and confidence `4.2` are all rejected
before anything is persisted, then the rule engine answers instead.

