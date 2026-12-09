# SlotMind — AI Re-Scheduling Engine

One repository, everything in it: the spec, the backend, and (from Phase 6) the frontend.
No submodules, no separate frontend repo, no generated code committed.

```
slotmind/
├── docs/        spec pack — acceptance criteria, BDD, plan, prompts, ADR decisions
├── backend/     Spring Boot 3.5 · Java 17 · Maven · H2 in-memory
├── frontend/    React 19 + Vite + TypeScript            (Phase 6, P-33…P-37)
└── ADR.md       final submission ADR                     (P-38, assembled from docs/ADR_DECISIONS.md)
```

## Quick start

### One command (integrated setup)

```powershell
.\start.ps1
```

From the repo root, `start.ps1` picks a free backend port (`8080`, else `8081`…`8090`), installs
`frontend/node_modules` if it is missing, boots Spring Boot until `GET /providers` answers, then runs
Vite with the proxy pointed at that port. Open <http://localhost:5173>. `Ctrl+C` stops Vite and the
backend; `.\start.ps1 -Stop` kills a backend left behind by an interrupted run. Other switches:
`-BackendPort 8081`, `-FrontendPort 5173`, `-SkipInstall`. Backend logs land in `.logs/`.

> **Execution policy:** if PowerShell refuses the script, run it once via
> `powershell -ExecutionPolicy Bypass -File .\start.ps1`.

### Manual (two terminals)

Terminal 1:

```bash
cd backend
mvn test                 # green with no LLM key and no network (AC-FND-01)
mvn spring-boot:run      # http://localhost:8080
```

Terminal 2:

```powershell
cd frontend
npm.cmd install
npm.cmd run dev           # http://localhost:5173
npm.cmd test              # frontend tests
```

> **Port note:** on this machine `:8080` is taken by Apache `httpd`, so the app fails to bind with
> `Web server failed to start. Port 8080 was already in use.` Run it with
> `mvn spring-boot:run -Dspring-boot.run.arguments=--server.port=8081` and start Vite with
> `VITE_BACKEND_URL=http://localhost:8081 npm.cmd run dev` (`vite.config.ts` reads that variable,
> defaulting to `:8080`). `start.ps1` does both automatically.

## What works today

| Area | State | Evidence |
|---|---|---|
| Boot + seed | App boots; `data.sql` loads Addendum A — 5 providers, 6 slots, 4 appointments, every slot in the future | `AC-FND-01`, `AC-FND-02` (`SeedContractTest`) |
| Error contract | Every failure returns one envelope `{timestamp, status, code, message, path}`; no stack traces leak | `AC-FND-04` (`GlobalExceptionHandlerTest`) |
| CORS | `http://localhost:5173` and `:4200` allowed for `GET, POST, PATCH, OPTIONS` | `AC-FND-05` |
| Test harness | The loop's `TaskExecutor` is an injected bean; tests contribute a `@Primary` deterministic one (work runs on a worker thread and is joined), so no assertion races the production pool | `AC-FND-06` (`SynchronousTaskExecutorTestConfig`) |
| Test fixtures | `TestData` builder adds providers, slots and appointments on top of the seed; `data.sql` is never edited for a test | `AC-FND-02` (`TestDataFixtureTest`) |
| Domain rules | Four explicit state machines (appointment, slot, provider, suggestion) as pure units; an illegal move throws `IllegalStateTransition` and can never half-apply | `AC-DOM-01`…`AC-DOM-05` (`*StateMachineTest`) |
| Persistence | Four JPA entities own the schema (`schema.sql` deleted); `Slot` carries `@Version`, so a stale write is rejected by the database and a double-booking becomes a 409 | `AC-DOM-11`, `AC-DOM-14` (`FullGraphPersistenceTest`, `SlotOptimisticLockingTest`) |
| Booking | Booking an `OPEN` slot creates a `CONFIRMED` appointment and flips the slot to `BOOKED` in one transaction; new ids continue the seed series (`APT-005`) | `AC-DOM-10` (`AppointmentServiceBookingTest`) |
| Scheduling engine | `RuleBasedSchedulingStrategy` ranks the clinician's own earliest slot (`0.90`), falls back to the same specialty at another clinician (`0.75`), and returns an empty list when nothing fits; candidates exclude booked, cancelled, past, own, too-short and offline-provider slots, ordered deterministically | `AC-ENG-01`…`AC-ENG-12` (`RuleBasedSchedulingStrategyTest`, `CandidateSlotsTest`) |
| Atomic accept | Accepting performs four moves in one transaction — appointment → `RESCHEDULED`, old slot → `OPEN`, new slot → `BOOKED`, suggestion → `ACCEPTED` — supersedes pending siblings, and turns two colliding accepts into exactly one `200` and one `409` | `AC-CONC-01`…`AC-CONC-12` (`SuggestAndAcceptServiceTest`, `ConcurrentAcceptTest`, `AcceptRollbackTest`) |
| AI strategy | Two prompts (offline vs cancelled), tolerant JSON parsing, validation against live data, reasoning sanitiser; no key, a gateway failure or unusable output degrades to the rule engine with `strategyUsed = RULE_BASED, degraded = true` | `AC-AI-01`…`AC-AI-10`, `AC-AGT-09` (`AiSchedulingStrategyTest`, `AiFallbackIntegrationTest`) |
| Agentic loop | `PATCH /providers/{id}/status {OFFLINE}` fans out **after commit** over that clinician's `CONFIRMED` appointments on an injected `TaskExecutor` (PATCH returns before any suggestion exists); a cancelled slot reuses the same pipeline; the same reason is deduped; zero candidates produces a no-option escalation card; one failing appointment cannot stop the batch | `AC-AGT-01`…`AC-AGT-14` (`com.slotmind.agent.*Test`) |
| Front desk | Responsive dashboard polls appointments, suggestions, providers, and slots; accept/reject, offline trigger, conflicts, and retry/empty/loading states are exercised with HTTP-mocked UI tests | `AC-UI-01`…`AC-UI-10` (`frontend/src/App.test.tsx`, `frontend/src/hooks/usePolling.test.tsx`) |

The current working tree includes Phase 7's final architecture record and five-minute demo at
[`ADR.md`](ADR.md). See [`docs/IMPLEMENTATION_PLAN.md`](docs/IMPLEMENTATION_PLAN.md) for the original plan.

## Seed reality

The clinic has exactly **two** `OPEN` slots: `SLT-004` (PRV-002, SPECIALIST, +180m) and
`SLT-005` (PRV-004, GENERAL, +150m). Dr. Sarah Chen (`PRV-001`) owns `APT-001` (John Martinez,
ROUTINE) and `APT-002` (Emily Watson, FOLLOW_UP), both GENERAL visits that contend for `SLT-005` by
design. Dr. Priya Sharma (`PRV-003`) is the only PEDIATRIC clinician, so `APT-003` (Aisha Patel,
URGENT) has zero alternates and must escalate as `NO_OPTION`.

`backend/src/main/resources/data.sql` is **Addendum A and is never edited for a test** — test-specific
rows come from the `TestData` fixture builder (P-04).

## Conventions

- Commit as `<type>(<area>): <behaviour> [AC-ID]`; every behavioural test's name carries its AC ID.
- Red → green → refactor, one acceptance criterion at a time (`docs/PROMPTS.md`).
- Keep it boring: no dependency is added until a prompt actually needs it.

## Status of this build

The current working tree contains the Phase 0–7 implementation. `mvn test` runs 123 backend tests green
without an LLM key; the frontend has 7 passing tests and a successful production build.
