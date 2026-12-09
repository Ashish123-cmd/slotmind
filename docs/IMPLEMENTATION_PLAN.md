# SlotMind — TDD Implementation Plan (5 hours)

## The one decision that shapes this plan

The brief's own timeline puts AI before the agentic loop. **We invert that.**

> Build **domain → engine → atomic accept → async loop → AI → UI → ADR**.

Reason: AI is the only component whose external dependency can fail during a live demo. If the rule engine,
the loop and the accept transaction are already green, a missing API key costs you *zero* demo points —
everything still works, degraded. If you build AI first and the LLM flakes, your demo is dead at minute 20.

## Test strategy

| Layer | Tooling | Speed | What it proves |
|---|---|---|---|
| Domain unit | JUnit 5 + AssertJ, **no Spring** | ms | state machines, booking rules, candidate filtering |
| Strategy unit | JUnit 5 + fake `LlmGateway` | ms | ordering, prompt content, response validation |
| Web slice | `@WebMvcTest` + MockMvc | ~1s | paths, status codes, error envelope, validation |
| Persistence slice | `@DataJpaTest` (H2) | ~1s | mappings, `@Version`, seed contract, dedupe queries |
| Integration | `@SpringBootTest` + **synchronous TaskExecutor** | ~2s | loop, accept transaction, rollback |
| Async | `@SpringBootTest` + Awaitility | ~2s | "returns before suggestions exist" |
| Concurrency | `@SpringBootTest` + 2 threads + latch | ~2s | exactly one accept wins |
| LLM client | WireMock (optional) | ~1s | HTTP client parses/retries; not required if gateway is stubbed |
| UI | Vitest + React Testing Library + MSW | ms | badges, accept/reject, polling, error states |

Two test profiles matter and are worth wiring on day one:

* `application-test.yml` — H2 in-memory, `slotmind.scheduling.strategy=RULE_BASED`, no LLM key.
* a `@TestConfiguration` that overrides the loop's `TaskExecutor` with a **synchronous** one, so the async path
  is deterministic everywhere except the two tests that deliberately assert asynchrony (`AC-AGT-01`, `AC-AGT-12`).

## Module map (backend)

```
com.slotmind
├── SlotMindApplication
├── config        AsyncConfig · SchedulingProperties · StrategyRegistryConfig · CorsConfig
├── domain
│   ├── model     Appointment · Provider · Slot · RescheduleSuggestion
│   │             AppointmentStatus · ProviderStatus · SlotStatus · SuggestionStatus
│   │             AppointmentType · Specialty · TriggerReason · StrategyType · StateMachine
│   └── exception SlotNotAvailable · ProviderOffline · IllegalStateTransition · SuggestionConflict
├── repository    AppointmentRepository · ProviderRepository · SlotRepository · SuggestionRepository
├── scheduling    SchedulingStrategy · RescheduleRequest · ReassignmentCandidate · CandidateSlots
│   ├── rule      RuleBasedSchedulingStrategy
│   ├── ai        AiSchedulingStrategy · prompt/OfflinePrompt · prompt/SlotCancelledPrompt
│   │             LlmResponseParser · CandidateValidator
│   └── registry  StrategyRegistry
├── ai            LlmGateway (interface) · NoopLlmGateway · HttpLlmGateway (Gemini/Groq/Ollama)
├── service       AppointmentService · ProviderService · SlotService
│                 SuggestService (orchestrates strategy + validation + fallback + persistence)
│                 AcceptSuggestionService (the one transaction)
├── event         ProviderStatusChangedEvent · SlotStatusChangedEvent
├── agent         RescheduleAgent (AFTER_COMMIT listeners) · TriggerDispatcher
└── web           AppointmentController · ProviderController · SlotController · SuggestionController
                  dto/* · GlobalExceptionHandler
```

## Time budget

| Phase | Minutes | Cumulative | Prompts | Ends with |
|---|---|---|---|---|
| 0 · Skeleton + harness | 25 | 0:25 | P-01…P-04 | `mvn test` green, app boots, seed loaded |
| 1 · Domain model & booking | 55 | 1:20 | P-05…P-11 | book/validate/list green, optimistic lock proven |
| 2 · Strategy contract + rule engine | 45 | 2:05 | P-12…P-16 | nearest-same-provider → specialty fallback → empty |
| 3 · Atomic accept | 40 | 2:45 | P-17…P-21 | accept/reject + 409 races **green** ← demo core done |
| 4 · Agentic loop | 40 | 3:25 | P-22…P-27 | `PRV-001 → OFFLINE` ⇒ 2 suggestions, async, deduped |
| 5 · AI strategy + fallback | 45 | 4:10 | P-28…P-32 | two prompts, validation, degrade-not-drop |
| 6 · Front-desk UI | 40 | 4:50 | P-33…P-37 | full demo path clickable in the browser |
| 7 · ADR + demo + submit | 30 | 5:20 | P-38 | `ADR.md`, repo public, 5-min script rehearsed |

> Over budget? The cut-list is at the bottom of this file. Cut from the **bottom up**, never from Phase 3.

## Running order inside every prompt (the loop you repeat 37×)

1. **RED** — write *only* the test. Run it. Confirm it fails **for the right reason** (not a compile error you don't understand).
2. **GREEN** — smallest production code that passes. No speculative generality.
3. **REFACTOR** — remove duplication, name things, keep tests green.
4. **COMMIT** — `<type>(<area>): <behaviour> [AC-ID]`.
5. Move to the next prompt. Never let two reds coexist.

## Definition of done per task (for T-6 scoring)

| Task | Done when |
|---|---|
| T-1 | AC-DOM-01…15, AC-API-01…06, AC-FND-02/03 green |
| T-2 | AC-ENG-01…11 green; adding a third strategy is a 1-file change |
| T-3 | AC-AI-01…11 green; LLM absent ⇒ still a suggestion, flagged degraded |
| T-4 | AC-AGT-01…13 green; `PRV-001` demo tip produces exactly 2 suggestions |
| T-5 | AC-UI-01…10 green; badges + polling + all three UI states |
| T-6 | Every Q in `ADR_DECISIONS.md` answered with Context→Options→Decision→Tradeoffs + file pointers |

---

## What to cut when you are behind (cut from the top down, never touch Phase 3)

| Order | Cut | Cost | Why it is safe to cut |
|---|---|---|---|
| 1 | SSE streaming (AC-AI-11) | −5 bonus | Pure bonus, no floor points. |
| 2 | UI ceiling: day view, waitlist panel, provider load (AC-UI-11…) | −8 | Reward already banked by the floor. |
| 3 | AI strategy (P-28…P-32) | −25 | **Dangerous but survivable**: the rule engine + loop + accept still demo end-to-end. Only do this with <45 min left. |
| 4 | `SUPERSEDED` handling (AC-CONC-06) | −1 | Cosmetic; add a TODO + ADR note instead of code. |
| 5 | Duration filter (AC-ENG-05 half) | −2 | Note it as a sprint-2 item (`Appointment duration varies by type`). |
| — | **Never cut** | — | Atomic accept (P-18), the offline trigger (P-22…P-24), the 409 race (P-20), badges + polling in the UI. Those 4 items *are* the demo. |

## Risk register

| Risk | Probability | Mitigation baked into the plan |
|---|---|---|
| LLM key missing / rate-limited / venue wifi dead | High | `NoopLlmGateway` fallback (P-29) + strategy switch defaulting to `RULE_BASED` (AC-ENG-10). Demo never depends on the network. |
| Async makes tests flaky | High | Synchronous `TaskExecutor` in tests (AC-FND-06); only 2 tests assert real asynchrony, and they use Awaitility, never `Thread.sleep`. |
| Two suggestions, one slot — double-book at accept | Medium | Optimistic lock on `Slot` (P-06) proven by a 2-thread test (P-20) *before* the AI exists. |
| JPA lazy-load / serialisation cycles | Medium | DTOs from day one (AC-API-06). |
| Time lost to CORS | High, cheap to fix | Do it in P-03, not at minute 250. |
| Scope creep into rooms/waitlist | Medium | They are explicitly listed as sprint 2/3 in `ADR_DECISIONS.md` under "extensibility and exclusions" — that is where they earn points, not in code. |

## Rehearsal (do this at minute ~285, before you touch your demo)

1. `git clone` your own public repo into a temp folder → `mvn test` → must be green with no API key.
2. `mvn spring-boot:run` + `npm run dev` → walk the 8-step script in `ADR_DECISIONS.md` §3.
3. Time it. If it is over 5 minutes, cut the slot-cancelled trigger from the live demo and *show it as a test log* instead.
4. Keep a terminal ready with the two `curl` commands, in case the UI misbehaves in front of the judges.
