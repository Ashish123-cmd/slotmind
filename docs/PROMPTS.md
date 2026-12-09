# SlotMind — Prompt Sequence (38 red→green→refactor cycles)

## How to use this file

Work top to bottom. Each prompt is one cycle and should take 5–15 minutes.

Rules for every prompt you paste:

* **One test at a time.** If the agent writes three tests and all the code, the cycle is worthless.
* **The agent must show you the failing test and the red output before implementing.**
* **No mocking the class under test.** Stub only `LlmGateway`, repositories in unit tests, and `Clock`.
* **Never touch `data.sql`.** Test-specific data comes from a fixture builder (`TestData`), so Addendum A stays byte-identical.
* Prompt template is always: *"RED first, then stop and show me"*.

The preamble below is prepended mentally to every prompt — you don't need to retype it.

> You are pair-programming on SlotMind (Java 17, Spring Boot 3.x, JPA, H2, Maven, JUnit 5, AssertJ).
> Obey `docs/ACCEPTANCE_CRITERIA.md` and `docs/ADR_DECISIONS.md`.
> Work in **one red→green→refactor cycle only**. Write the failing test first, run `mvn -q test -Dtest=<Class>`,
> paste the failure, then write the minimum production code to pass, then refactor.
> Do not create files outside the packages named. Do not modify `data.sql`. Do not add dependencies.

---

## Phase 0 — Skeleton + test harness (25 min)

### P-01 · Project skeleton that boots
**Goal:** `backend/` Maven module, `SlotMindApplication`, `application.yml` (H2 in-memory, `ddl-auto=create-drop`), `data.sql` = Addendum A verbatim, `application-test.yml`, a synchronous `TaskExecutor` test config.
**Red:** `SlotMindApplicationTests.contextLoads()` — fails because no application class exists.
**Done when:** `mvn test` green, app boots on :8080.
**Commit:** `chore(boot): spring boot 3 skeleton with H2 + addendum-A seed [AC-FND-01]`

### P-02 · Seed contract test
**Red:** `@DataJpaTest` asserting 5/6/4 rows and that all `start_time` values are in the future.
**Done when:** AC-FND-02 green; the test proves the seed is untouched.
**Commit:** `test(seed): addendum A loads unchanged [AC-FND-02]`

### P-03 · Error envelope + global handler
**Red:** `@WebMvcTest` hitting a non-existent path/validation failure, asserting `{timestamp,status,code,message,path}`.
**Done when:** AC-FND-04 + AC-FND-05 (CORS) green.
**Commit:** `feat(web): uniform error envelope + cors [AC-FND-04]`

### P-04 · Fixture builder for tests
**Red:** `TestData` builder used by one trivial `@DataJpaTest` that creates an extra provider with two open slots and reads them back.
**Done when:** fixtures work without touching `data.sql` — every later test depends on this.
**Commit:** `test(support): test data fixture builder [AC-FND-02]`

---

## Phase 1 — Domain model, state machines, booking (55 min)

### P-05 · Enums + state machines as pure units
**Red:** `AppointmentStateMachineTest` — legal path passes, `COMPLETED→RESCHEDULE_PENDING` throws `IllegalStateTransition`. Same for `Slot`, `Provider`, `Suggestion`.
**Done when:** AC-DOM-01…05 green, no Spring context involved.
**Commit:** `feat(domain): explicit state machines for all four aggregates [AC-DOM-01..05]`

### P-06 · Entities + JPA mappings + `@Version` on Slot
**Red:** `@DataJpaTest` persisting a full graph and reading it back; a second test that saves a stale `Slot` and expects `OptimisticLockingFailureException`.
**Done when:** AC-DOM-11 + AC-DOM-14 green.
**Commit:** `feat(domain): jpa entities with optimistic locking on slot [AC-DOM-11]`

### P-07 · Book an appointment — happy path
**Red:** `@SpringBootTest` `bookingOpenSlotConfirmsAppointmentAndBooksSlot()` — asserts appointment `CONFIRMED` **and** slot `BOOKED` (AC-DOM-10).
**Done when:** green; use `PRV-004` + `SLT-005`.
**Commit:** `feat(booking): book open slot transactionally [AC-DOM-10]`

### P-08 · Booking rejections (4 cases, one table test)
**Red:** parameterised test over `SLOT_NOT_AVAILABLE` (booked + cancelled), `PROVIDER_OFFLINE`, `SLOT_PROVIDER_MISMATCH`.
**Done when:** AC-DOM-06…09 green, and **no row is created** on rejection.
**Commit:** `feat(booking): reject unavailable slot, offline provider, mismatched provider [AC-DOM-06..09]`

### P-09 · Booking validation
**Red:** blank patient name, unknown type ⇒ 400 `VALIDATION_FAILED`.
**Done when:** AC-DOM-13 green.
**Commit:** `feat(booking): validate patient name and appointment type [AC-DOM-13]`

### P-10 · `GET /appointments` with filters
**Red:** `@WebMvcTest` — filter by status, then status+providerId, then status+type.
**Done when:** AC-DOM-12 green.
**Commit:** `feat(api): filterable appointment list [AC-DOM-12]`

### P-11 · Provider/slot read endpoints + status PATCH skeleton
**Red:** `PATCH /providers/{id}/status` with unknown id ⇒ 404; invalid enum ⇒ 400; `GET /providers`, `GET /slots` shape.
**Done when:** AC-API-01/02/05 green. **No loop yet** — that is P-22.
**Commit:** `feat(api): provider and slot endpoints [AC-API-01]`

---

## Phase 2 — Strategy contract + rule engine (45 min)

### P-12 · `CandidateSlots` — the domain boundary
**Red:** pure unit test over a hand-built world: excludes booked / cancelled / past / own slot / too-short slot / offline provider, keeps `BUSY` providers, and sorts deterministically.
**Done when:** AC-ENG-05/06/07 green with **no Spring context**.
**Commit:** `feat(engine): candidate slot filtering at the domain boundary [AC-ENG-05..07]`

### P-13 · Contract + registry + first rule
**Red:** `RuleBasedSchedulingStrategyTest` — same provider has an open slot ⇒ that slot is first, `sameProvider=true`, `confidence=0.90`. Plus a registry test: unknown configured type fails fast at startup.
**Done when:** AC-ENG-01/02/09/11 green.
**Commit:** `feat(engine): strategy contract, registry and same-provider rule [AC-ENG-01..02]`

### P-14 · Specialty fallback
**Red:** own provider has no open slot, another provider of the same specialty does ⇒ that provider's earliest slot first, `alternateProvider=true`, `confidence=0.75`, reasoning names the provider change.
**Done when:** AC-ENG-03 green. This is the exact Addendum A case for `PRV-001`.
**Commit:** `feat(engine): specialty fallback when own provider has no availability [AC-ENG-03]`

### P-15 · Empty result + up to 3 ranked alternatives
**Red:** no specialty match ⇒ `List.of()` (not null, not throw). Three feasible slots ⇒ 3 distinct candidates, ranked.
**Done when:** AC-ENG-04/08 green. **`PRV-003` OFFLINE is your manual check.**
**Commit:** `feat(engine): empty result and ranked alternates [AC-ENG-04..08]`

### P-16 · Runtime switch + third-strategy extensibility
**Red:** flip `slotmind.scheduling.strategy` between two verifying fakes ⇒ the other fake is called; register a throwaway third strategy ⇒ it is selectable with zero changes to call sites. Confidence clamping (`1.7 → 1.0`) in the same cycle.
**Done when:** AC-ENG-10/12 + AC-DOM-15 green. This test *is* your ADR-2 evidence.
**Commit:** `feat(engine): runtime strategy switch and registry extensibility [AC-ENG-10]`

---

## Phase 3 — Atomic accept (40 min) ← the demo lives here

### P-17 · `SuggestService` + manual suggest endpoint
**Red:** `POST /appointments/APT-001/suggest` ⇒ 201, one `PENDING` suggestion with `triggerReason=INITIAL`, appointment becomes `RESCHEDULE_PENDING`, and the strategy bean was called **once** with the correct `RescheduleRequest`.
**Done when:** AC-AGT-13 green; this is the seam every later prompt reuses.
**Commit:** `feat(suggest): manual suggestion via the shared strategy contract [AC-AGT-13]`

### P-18 · Accept — one transaction
**Red:** accept ⇒ appointment `RESCHEDULED` with the new slot, **old slot `OPEN`**, **new slot `BOOKED`**, suggestion `ACCEPTED`.
**Done when:** AC-CONC-01 green. Write it as one test with four assertions; do not split it, the point *is* atomicity.
**Commit:** `feat(accept): atomic accept frees old slot and books new one [AC-CONC-01]`

### P-19 · Accept guard rails
**Red:** accept a non-`PENDING` suggestion ⇒ 409; accept when the target slot was booked in the meantime ⇒ 409 `SLOT_ALREADY_BOOKED`; accept a `no-option` suggestion ⇒ 409 `NOTHING_TO_ACCEPT`.
**Done when:** AC-CONC-03/04/10 green and the suggestion **stays** `PENDING` on conflict.
**Commit:** `feat(accept): guard rails for stale and no-option suggestions [AC-CONC-03..04]`

### P-20 · The double-booking race
**Red:** two suggestions point at `SLT-005`; accept both ⇒ exactly one 200 and one 409. Then the same assertion with two real threads and a `CountDownLatch`.
**Done when:** AC-CONC-02/09 green. **This is the money shot of your demo — do not skip it.**
**Commit:** `test(accept): concurrent accepts cannot double-book a slot [AC-CONC-02]`

### P-21 · Reject + supersede siblings + rollback
**Red:** reject ⇒ `REJECTED`, appointment stays `RESCHEDULE_PENDING`, slots untouched. Accept one of two ⇒ the sibling becomes `SUPERSEDED`. Force an exception mid-accept ⇒ nothing changed anywhere.
**Done when:** AC-CONC-06/07/08 green (decision `D-7`).
**Commit:** `feat(accept): reject, supersede siblings, verified rollback [AC-CONC-06..08]`

---

## Phase 4 — Agentic loop (40 min)

### P-22 · Domain events + the synchronous skeleton
**Red:** publishing `ProviderStatusChangedEvent(OFFLINE)` produces suggestions in a `@SpringBootTest` with the **synchronous** test executor; `BUSY` produces none; `PATCH` for an unknown provider 404s and emits nothing.
**Done when:** AC-AGT-02…05/14 green. No async yet — get the logic right first.
**Commit:** `feat(agent): offline trigger fans out to confirmed appointments [AC-AGT-02..05]`

### P-23 · AFTER_COMMIT semantics
**Red:** a status change that rolls back ⇒ provider keeps its old status **and** zero suggestions exist.
**Done when:** AC-AGT-11 green. (`@TransactionalEventListener(phase = AFTER_COMMIT)`.)
**Commit:** `feat(agent): loop runs only after commit [AC-AGT-11]`

### P-24 · Slot-cancelled trigger through the same pipeline
**Red:** cancelling `SLT-001` ⇒ exactly one `SLOT_CANCELLED` suggestion for `APT-001`; cancelling the empty `SLT-005` ⇒ none.
**Done when:** AC-AGT-06 green; the shared pipeline is asserted by the fact that both triggers reuse one handler method.
**Commit:** `feat(agent): slot-cancelled trigger reuses the shared pipeline [AC-AGT-06]`

### P-25 · Dedupe and multi-reason coexistence
**Red:** offline twice ⇒ still 2 suggestions (AC-AGT-07). Offline then slot-cancel ⇒ `APT-001` has two pending suggestions with different reasons (AC-AGT-08).
**Done when:** both green; add the `existsBy…` query as a real repository method, not in-memory filtering.
**Commit:** `feat(agent): dedupe per trigger reason [AC-AGT-07..08]`

### P-26 · Real asynchrony
**Red:** with the **default** executor, `PATCH … OFFLINE` returns before suggestions exist (assert the count is 0 immediately, then Awaitility ≤ 2 s for 2).
**Done when:** AC-AGT-01 green. Use Awaitility — never `Thread.sleep`.
**Commit:** `feat(agent): loop dispatches on the injected task executor [AC-AGT-01]`

### P-27 · Isolation of failures inside the batch
**Red:** make the strategy throw for `APT-001` only ⇒ `APT-002` still gets a suggestion and the HTTP call is 200.
**Done when:** AC-AGT-12 green.
**Commit:** `feat(agent): per-appointment failure isolation [AC-AGT-12]`

---

## Phase 5 — AI strategy + fallback (45 min)

### P-28 · `LlmGateway` interface + `NoopLlmGateway`
**Red:** with no key configured the gateway bean exists, returns empty, and the context still starts.
**Done when:** AC-AI-10 green **before any HTTP client exists** — this is what keeps the demo safe.
**Commit:** `feat(ai): gateway abstraction with a no-op implementation [AC-AI-10]`

### P-29 · Prompt builders (two of them)
**Red:** two tests asserting the offline prompt mentions an alternate clinician and the cancelled prompt asks to keep the same clinician; both contain the candidate slots, ISO times, urgency and trigger reason.
**Done when:** AC-AI-01/02 green. Snapshot the built prompt in the test so the ADR can quote it.
**Commit:** `feat(ai): separate prompts for offline and cancelled triggers [AC-AI-01..02]`

### P-30 · Response parsing
**Red:** fenced JSON, prose-wrapped JSON, and a clean JSON object all parse to the same value object; missing `alternateProviderId` is fine.
**Done when:** AC-AI-03 green.
**Commit:** `feat(ai): tolerant parsing of the LLM response contract [AC-AI-03]`

### P-31 · Validation of AI output
**Red:** table-driven — unknown slot, non-candidate slot, slot that went `BOOKED` after the prompt was built, `OFFLINE` alternate provider, confidence `4.2` ⇒ all rejected or clamped, nothing thrown.
**Done when:** AC-AI-04…07 green. This is the "AI can be wrong and it doesn't matter" test.
**Commit:** `feat(ai): validate AI output against live data [AC-AI-04..07]`

### P-32 · Reasoning sanitiser + degraded fallback wiring
**Red:** reasoning containing `APT-001` / `PROVIDER_OFFLINE` is cleaned; AI throwing or returning nothing ⇒ suggestion persisted from the rule engine with `strategyUsed=RULE_BASED, degraded=true`.
**Done when:** AC-AI-08/09 + AC-AGT-09 green. **Demo check: unset the key, trigger, still get suggestions.**
**Commit:** `feat(ai): sanitise reasoning and degrade to rule-based [AC-AI-09]`

---

## Phase 6 — Front-desk UI (40 min)

> Frontend tests: Vitest + React Testing Library + MSW. Mock the HTTP layer, never the components' props.
> One prompt = one component + one test file.

### P-33 · API client + typed models + polling hook
**Red:** `usePolling` test — fetches on mount, refetches on interval (fake timers), dedupes by id, exposes `loading`/`error`.
**Done when:** the hook is testable without a browser; AC-UI-06/07 foundations exist.
**Commit:** `feat(ui): api client and polling hook [AC-UI-06]`

### P-34 · Pending suggestion card
**Red:** renders patient, type, slot time, provider, confidence, reasoning; badge text is `PROVIDER_OFFLINE` / `SLOT_CANCELLED` / `MANUAL`; a `no-option` suggestion renders the escalation variant instead of a slot.
**Done when:** AC-UI-01/02/09 green.
**Commit:** `feat(ui): suggestion card with trigger badges [AC-UI-01..02]`

### P-35 · Accept / reject interactions
**Red:** accept calls the API, disables the button in flight, removes the row on 200, **shows the 409 message inline and keeps the row** on conflict; reject marks the row rejected.
**Done when:** AC-UI-03/04/05 green. Do not swallow the 409 — it is the demo.
**Commit:** `feat(ui): accept and reject with conflict feedback [AC-UI-03..05]`

### P-36 · Provider panel (this is your demo trigger)
**Red:** lists providers with status; a "Set offline" action calls `PATCH /providers/{id}/status` and shows a pending state, then the list refreshes and new suggestions appear from polling.
**Done when:** AC-UI-08 green; you can run the whole demo with clicks only.
**Commit:** `feat(ui): provider panel with offline trigger [AC-UI-08]`

### P-37 · Slot panel + empty/loading/error states
**Red:** slots render with status styling; empty state says "no affected appointments"; error state offers retry; skeletons during load.
**Done when:** AC-UI-07/10 green. Ceiling items (day view, waitlist, load) only if Phase 6 finished early.
**Commit:** `feat(ui): slot panel and all three UI states [AC-UI-07..10]`

---

## Phase 7 — ADR, demo, submit (30 min)

### P-38 · Assemble `ADR.md` and rehearse
**Prompt:** "Turn `docs/ADR_DECISIONS.md` into the final `ADR.md`: keep Context→Options→Decision→Tradeoffs, replace every placeholder pointer with real `file:line`, add the demo script (§3), the explicit exclusions (sprint 2/3), and a short 'what I would do next' section. Then print a 5-minute demo script with exact clicks and the two fallback `curl` commands."
**Done when:** every ADR section cites real code, `mvn test` is green on a fresh clone with no API key, repo is public, demo is under 5 minutes.

## Total: 38 prompts · ~5 h 20 m of build time

If you finish Phase 5 early, spend the slack on `P-20` (concurrency) and `P-35` (the 409 UX) — those two are worth more
than any bonus feature, because they are the only visible proof that you solved the *real* problem in the brief.

---

## Appendix A — Turning an entry into a literal paste-ready prompt

Every entry above compresses the same five sentences. When you paste, expand it like this:

> **P-18 example, verbatim prompt**
>
> ```
> Context: SlotMind, Java 17 + Spring Boot 3.x + JPA/H2. Read docs/ACCEPTANCE_CRITERIA.md (AC-CONC-01)
> and docs/ADR_DECISIONS.md (D-3, ADR-3) before starting.
>
> Task: ONE red→green→refactor cycle for "accepting a suggestion is atomic".
>
> 1. RED. Create AcceptSuggestionServiceTest with a single test:
>    accept_shouldRescheduleAppointmentAndSwapSlots() annotated
>    @DisplayName("AC-CONC-01 accept frees the old slot and books the new one atomically").
>    Use the Addendum A seed: accept the suggestion for APT-001 -> SLT-005.
>    Assert four things: APT-001 is RESCHEDULED and points at SLT-005; SLT-001 is OPEN;
>    SLT-005 is BOOKED; the suggestion is ACCEPTED.
>    Do NOT write production code yet. Run `mvn -q test -Dtest=AcceptSuggestionServiceTest`
>    and paste the failure output.
>
> 2. Wait for my go-ahead, then GREEN with the minimum code: one @Transactional method on a new
>    AcceptSuggestionService called from SuggestionController. No new dependencies, no extra files.
>
> 3. REFACTOR only if duplication appears, re-running the same test.
>
> Constraints: do not modify data.sql; do not touch Slot/@Version (it exists); do not implement
> SUPERSEDED yet (that is P-21); keep the diff inside service/, web/ and the new test.
> Finish by printing the commit message: feat(accept): atomic accept frees old slot and books new one [AC-CONC-01]
> ```

## Appendix B — Frontend prerequisites (do once, before P-33)

```powershell
cd slotmind
npm create vite@latest frontend -- --template react-ts
cd frontend
npm i
npm i -D vitest @testing-library/react @testing-library/user-event @testing-library/jest-dom msw jsdom
```

Then add to `vite.config.ts`: `test: { environment: 'jsdom', setupFiles: './src/setupTests.ts' }` and a dev proxy
mapping `/appointments`, `/providers`, `/slots`, `/suggestions` → `http://localhost:8080` (decision `D-1`).

## Appendix C — If you only have 90 minutes left

Run exactly these seven: `P-18` (accept), `P-20` (409 race), `P-22` (offline fan-out), `P-26` (real async),
`P-34` (card), `P-35` (accept/reject + 409 UX), `P-38` (ADR). That set demos the whole brief and still scores the
floor on every task.
