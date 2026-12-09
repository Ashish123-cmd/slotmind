# SlotMind — Build Pack (Acceptance Criteria · BDD · TDD Plan · Prompt Sequence)

Build pack for the **SlotMind AI Re-Scheduling Engine** hackathon brief
(Spring Boot 3.x + React 18 or Angular 17, solo, 5 hours, 115 pts).

No application code lives here yet. These documents are the *spec* you drive the build from,
test-first. Every behaviour is written so it can become a failing test **before** it becomes code.

## Files

| File | Purpose | Pts defended |
|---|---|---|
| `ACCEPTANCE_CRITERIA.md` | 94 atomic, testable criteria (56 × P0, 35 × P1, 3 × P2). Each has an ID (`AC-DOM-06`) that you put in the test name and the commit message. | T-1…T-6 |
| `BDD_SCENARIOS.md` | Gherkin for every observable behaviour, anchored to the Addendum A seed. Two execution modes: real Cucumber, or JUnit tests whose names mirror the scenarios. | T-1…T-5 |
| `IMPLEMENTATION_PLAN.md` | Phased red→green→refactor plan that fits 5 hours, incl. test-pyramid layout, module map and a "what to cut when you're behind" list. | all |
| `PROMPTS.md` | 38 small copy-paste prompts, one red→green→refactor cycle each, in dependency order. | all |
| `ADR_DECISIONS.md` | The 5 ADR questions + 3 design-depth questions answered as Context→Options→Decision→Tradeoffs, plus 10 ambiguity decisions (`D-1`…`D-10`) that the brief leaves open. | T-6 (20 pts) |

## Suggested project root

```
slotmind/
  docs/            <- this pack
  backend/         <- Spring Boot 3.x, Java 17+, Maven, H2
  frontend/        <- React 18 + Vite + TypeScript
  ADR.md           <- final submission ADR (assembled from ADR_DECISIONS.md)
```

## How to use the pack in 5 hours

1. **Read only the `P0` rows of `ACCEPTANCE_CRITERIA.md`** (15 min). There are 56 of them, but roughly 20 carry the demo — the four expensive ones are `AC-ENG-05`, `AC-AGT-01`, `AC-CONC-09` and `AC-UI-06`.
2. Open `IMPLEMENTATION_PLAN.md`, follow the phase order. It deliberately puts the **rule engine + agentic loop + atomic accept** *before* the AI strategy, so a broken LLM can never kill your demo.
3. Work through `PROMPTS.md` one prompt at a time. Each prompt is scoped to one test. Paste, review the red test, let it go green, commit.
4. Keep `ADR_DECISIONS.md` open while you code — it tells you *why* each decision was made, so the walkthrough can't surprise you.

## Non-negotiable invariants (memorise these)

1. **One live appointment per slot.** Enforced at accept time by optimistic locking, not by hope.
2. **Accept is one transaction.** appointment + old slot + new slot + suggestion move together, or nothing moves.
3. **Endpoints never block on AI.** The `PATCH` returns immediately; suggestions appear asynchronously.
4. **Failures degrade, never disappear.** LLM down / invalid output / no candidate slot ⇒ a suggestion still exists, visibly degraded.
5. **Only `CONFIRMED` appointments are affected.** `BUSY`, `RESCHEDULED`, `COMPLETED` are untouched.

## Seed reality (read before writing any test)

From Addendum A there are exactly **two `OPEN` slots in the whole clinic**:
`SLT-004` (PRV-002, SPECIALIST, +180m, 30m) and `SLT-005` (PRV-004, GENERAL, +150m, 30m).

* `PRV-001` OFFLINE ⇒ APT-001 + APT-002 both need GENERAL ⇒ **both suggestions point at `SLT-005`**. Contention is *by design* (see `D-4`); accept-time locking resolves it.
* `PRV-003` OFFLINE ⇒ APT-003 is URGENT + PEDIATRIC and PRV-003 is the only PEDIATRIC ⇒ **zero candidates** ⇒ `NO_OPTION` escalation path.
* `PRV-002` OFFLINE ⇒ no confirmed appointments ⇒ **no suggestions, no error**.
* Addendum A is never modified. Extra slots used for same-provider tests come from **test fixtures**, not from the seed.
