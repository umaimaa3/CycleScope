# CycleScope — Testing Strategy

## 1. Testing Principles

A feature is not complete just because the code compiles or the UI looks correct.

For each meaningful change:

1. Identify the expected behavior.
2. Add or update automated tests where practical.
3. Run the relevant test suite.
4. Run a build or broader regression tests when appropriate.
5. Record what passed, failed, or remains untested.

Do not modify tests simply to make incorrect behavior appear correct.

## 2. Baseline Verification

Before substantial implementation:

- [x] Identify the backend test framework and run command.
  - JUnit 5 and Mockito, provided by the existing Spring Boot test starters. Run with `./mvnw test` from `backend/`; a single class can be run with `-Dtest=<ClassName>`.
  - Database-dependent tests need a running local PostgreSQL server, `DB_PASSWORD`, and an existing `cyclescope_test` database (`CREATE DATABASE cyclescope_test;`). Flyway applies the migrations to it automatically. Tests never connect to the `cyclescope` development database.
  - `CycleLifecycleIntegrationTest` (added 2026-12-27) starts the whole backend and sends real HTTP requests through MockMvc to the services and the `cyclescope_test` database, with a fixed clock. Each test runs in a transaction that is rolled back, and the persistence context is cleared before each check so values are read back from the database. The test database was empty after the run.
- [x] Identify the frontend test framework and run command.
  - Vitest with React Testing Library and jsdom, installed on 2026-12-25 as development dependencies. Run with `npm test` from the repository root. Test files sit next to the code they test as `*.test.js` or `*.test.jsx`; `src/test/setup.js` adds the `jest-dom` matchers. Run `npm test` from PowerShell or cmd: from Git Bash, Vitest loads itself twice and every test file fails with "failed to find the current suite". `npm run build` and `npm run lint` are the other frontend checks.
  - `npm audit` reports vulnerabilities in existing dependencies (Vite, React Router, and ESLint's tooling): 21 before the test packages were added and 20 after. None come from the test packages. Updating dependencies is outside Milestone 3.
- [x] Run existing tests.
  - On 2026-11-13, `./mvnw test` ran all 15 backend tests with 0 failures, including the database-dependent `BackendApplicationTests.contextLoads`, which at that time ran against the development database without changing its schema. Since 2026-11-14, tests use the separate `cyclescope_test` database.
- [x] Run relevant builds.
  - The command-line Java environment is configured: Temurin JDK 21 is installed, `JAVA_HOME` points to it, and it precedes Java 8 on `PATH`. The backend compiles as part of the test run. On 2026-11-13, `npm run build` passed.
- [x] Record pre-existing failures separately from new failures.
  - Baseline at commit `c91c368`: no backend test failures. `npm run lint` reports 6 pre-existing errors: five `no-unused-vars` (`ovulation` in `PhaseTimeline.jsx`; `deckState` and `newShown` in `NutritionPlate.jsx`; `dateKey` in `CalendarPage.jsx`; `handleAddSymptom` in `DashboardPage.jsx`) and one `react-hooks/set-state-in-effect` in `NutritionPlate.jsx`. None block the build. All 6 were fixed during Milestone 3 (the last three on 2026-12-27); `npm run lint` now reports no errors, so treat any lint error as new.
- [ ] Identify which behaviors currently lack automated coverage.

Use the commands and dependencies actually present in the repository.

## 3. Cycle Lifecycle

### Starting a cycle

- [x] Recording the first actual start creates cycle 1 with `ACTIVE` status.
- [x] A second actual start completes the previous cycle.
- [x] The previous cycle's actual length is calculated correctly.
- [x] The new cycle receives the next cycle number.
- [x] The new cycle is `ACTIVE`.
- [x] Invalid or missing dates are handled appropriately.
  - A missing start date, a future start date, or a start date on or before the latest recorded cycle's start, is rejected before anything is saved. Today is accepted. The endpoint returns HTTP 400 Bad Request.
- [x] A new start inside the active cycle's current period, or less than 15 days after its start, is rejected (400).
  - Covered by `CycleHistoryServiceTest` (predicted period, logged period, minimum cycle length) and `PredictionEngineTest`. The calendar panel and Ghost prompt use `earliestNextStartDate` (`DayPanel.test.jsx`, `GhostPrompt.test.jsx`).

Covered by `CycleHistoryServiceTest` using a mocked repository and a fixed clock, and by `CycleHistoryControllerTest` for the HTTP responses. The full sequence (start, end, next start, undo, clear end) and the start rules are also verified against the test database by `CycleLifecycleIntegrationTest`. Not yet verified: that a failure while creating the new cycle rolls back the completion of the previous one.

### Ending a period

- [x] Actual end date is recorded.
- [x] Actual period length includes both start and end dates.
- [x] Ending a period does not complete the cycle.
- [x] Cycle length remains unset until the next actual start establishes it.
- [x] Invalid period ends are rejected.
  - A missing end date, an end before the cycle's start, or a future end returns HTTP 400. A missing cycle returns 404. A cycle that is not active returns 409. An end on the start date gives a one-day period.

Covered by `CycleHistoryServiceTest` and `CycleHistoryControllerTest`.

### Early and late starts

- [x] An early actual start overrides the existing projection.
  - A start 20 days into a predicted 28-day cycle makes today day 1, `NORMAL`, with the next expected date 28 days later (`CycleLifecycleIntegrationTest`).
- [x] A late cycle remains `ACTIVE` after the expected date.
  - On day 41 of a predicted 28-day cycle the state is `EXTENDED` and the cycle is still the only, active one (`CycleLifecycleIntegrationTest`).
- [x] Actual cycle day continues increasing without wrapping.
  - Covered by `PredictionServiceTest` with a fixed clock. The calendar now shows backend values, so it no longer wraps either.
- [x] Recording a new actual start completes the previous cycle and creates the new one.
  - Covered by `CycleHistoryServiceTest` with mocks and by `CycleLifecycleIntegrationTest` against the test database, including the shortest accepted cycle (15 days).

## 4. Historical Statistics

### Cycle-length prediction

- [x] Zero eligible measurements uses the configured fallback.
- [x] One eligible measurement uses the fallback.
- [x] Two eligible measurements use the fallback.
- [x] Three eligible measurements use a weighted average.
- [x] The five most recent eligible measurements are selected.
- [x] Older cycles receive lower weights.
- [x] Newer cycles receive higher weights.
- [x] Anomalous cycles are excluded.
- [x] Records without an actual cycle length are excluded from this calculation.

### Period-length prediction

- [x] The same minimum-history rule applies independently.
- [x] Period lengths are weighted correctly.
- [x] Missing period lengths do not invalidate otherwise usable cycle-length data.
- [x] Missing cycle lengths do not invalidate otherwise usable period-length data.
- [x] Anomalous cycles are excluded.
- [x] Rounding is consistent and tested.
  - Half-day averages round up for both cycle length (29.5 to 30) and period length (4.5 to 5).

Covered by `HistoricalStatisticsServiceTest` using a mocked repository. `CycleHistoryRepositoryTest` covers the repository query that retrieves completed cycles, and persistence of the anomaly flag, against the `cyclescope_test` database.

## 5. Prediction States and Ghost Mode

### State boundaries

Rules are in `PROJECT_SPEC.md` Section 4. With S the reference start, P the predicted cycle length, and d the days from S to today:

- [x] Day 0 (d = 0) is `NORMAL`.
- [x] The day before the expected date (d = P − 1) is `NORMAL`.
- [x] The expected date (d = P) is `NORMAL`.
- [x] The day after the expected date (d = P + 1) is `EXTENDED`.
- [x] The day before the Ghost threshold (d = P + 14) is `EXTENDED`.
- [x] The Ghost threshold (d = P + 15) is `GHOST`.
- [x] Days beyond the threshold are `GHOST`.
- [x] The boundaries move with P (tested with at least two predicted lengths).
  - The boundaries above are covered by `PredictionEngineTest` for P = 28 and P = 35, at the engine level. Not yet exposed through `PredictionService` or the API.
- [x] With no cycle history, the same rules apply from `CycleData.lastPeriod`.
  - `PredictionServiceTest` also covers the expected date, `EXTENDED`, and the Ghost threshold through `PredictionService`.

### Anomaly marking

- [x] Completing a cycle with an actual length of P + 15 flags it as anomalous.
- [x] Completing a cycle with an actual length of P + 14 does not flag it.
- [x] P is the predicted cycle length calculated before the cycle is completed.
  - Covered by `CycleHistoryServiceTest` with a mocked repository and statistics service. Recording the first cycle does not request a predicted length. Also verified against the test database by `CycleLifecycleIntegrationTest`: 43 days is anomalous and 42 is not (P = 28), undo clears the flag, and an anomalous 60-day cycle after three 30-day cycles is left out of the next prediction.

### Projections

- [x] Every prediction returns 3 future projected cycles, spaced P days apart, with period dates from the predicted period length.
- [x] `NORMAL`: the first projected start is the expected date.
- [x] `EXTENDED`: the first projected start is today, and moves forward one day per day.
- [x] `GHOST`: projected starts are the virtual pivot (S + P) plus multiples of P.
- [x] `GHOST`: the projected cycle containing today is included, followed by 3 future cycles; earlier ones are left out.
- [x] `GHOST`: the projected cycle day restarts at 1 on each projected start, and the projected phase matches it.
- [x] `projectedCycleDay` and `projectedPhase` are null outside `GHOST`.
- [x] The actual cycle day and `phase` are unchanged by the prediction state.
- [x] Existing DTO fields keep their meaning (`predictedStartDate` stays S + P).
  - Covered by `PredictionEngineTest` (start dates for each state, including the Mar 30 example) and `PredictionServiceTest` (period dates, projected cycle day and phase, null fields). `PredictionControllerTest` checks the JSON shape of `GET /api/prediction`.

### Ghost behavior

- [x] Prediction requests perform no database writes, including in Ghost mode.
- [x] The actual cycle remains `ACTIVE`.
- [x] No fabricated confirmed cycle is inserted.
  - `PredictionServiceTest` verifies that a Ghost prediction calls only `CycleHistoryService.getCurrentCycle()`, with mocked services.
- [x] A newly recorded actual start supersedes Ghost projections.
  - Predictions are derived from the active cycle on every request; `PredictionServiceTest` checks that a cycle starting today gives state `NORMAL` and projections from the new start.

Date-dependent tests use a fixed `Clock` rather than the system date.

### Ghost prompt and "still late" (Milestone 3)

- [x] `ghostPromptDue` is true in `GHOST` with no answer, and false outside `GHOST`.
- [x] After a "still late" answer, projections, projected cycle day, and projected phase are empty, and the prompt is not due.
- [x] On `late_confirmed_on` + P − 1 the answer is still in effect; on `late_confirmed_on` + P the prompt is due and projections return.
- [x] A "still late" answer is rejected for a cycle that is not active, or not in `GHOST` (409).
  - Covered by `CycleHistoryServiceTest` and `CycleHistoryControllerTest` (also 404 for a missing cycle).
- [ ] A period start or end can be logged while the answer is in effect.
- [x] `daysLate` is 0 up to the expected date and counts from the day after.
  - Covered by `PredictionEngineTest` and `PredictionServiceTest`. Logging a period while the answer is in effect has no check that blocks it, but no test covers it yet.

### Uncertain start dates and corrections (Milestone 3)

- [x] A period start logged as uncertain stores `start_date_uncertain` on the new cycle and does not flag the completed cycle as anomalous.
- [x] A cycle length gets half weight when its own start or the next cycle's start is uncertain; a period length only when its own start is uncertain.
- [x] A half-weight measurement counts towards the three-measurement minimum.
- [x] An anomalous cycle is excluded whether or not its start is uncertain.
  - Covered by `HistoricalStatisticsServiceTest` (own start, next completed start, next active start, period length, minimum, anomaly) and `CycleHistoryServiceTest`, with mocked repositories.
- [x] Undoing the latest start deletes the active cycle and reopens the previous cycle as `ACTIVE`, with its cycle length and anomaly flag cleared and its other fields kept.
- [x] Undoing the only cycle leaves no history, and predictions fall back to `CycleData.lastPeriod`.
  - The fallback itself is covered by the existing `PredictionServiceTest` case with no active cycle.
- [x] Undoing or clearing the period end of a cycle that is not active returns 409.
  - Covered by `CycleHistoryServiceTest` and `CycleHistoryControllerTest` with a mocked repository, including 404 for a missing cycle. The active cycle is deleted and flushed before the previous cycle is reopened, so there is never more than one `ACTIVE` cycle; this order is checked with mocks and, since 2026-12-27, against the test database by `CycleLifecycleIntegrationTest`, which also checks that calendar events are untouched by logging, undo, and clearing an end.

## 5a. Calendar Days (Milestone 3)

- [x] Completed-cycle days are confirmed, with phases from that cycle's actual lengths and period days from the logged start through the logged end.
- [x] A completed cycle with no logged end marks only its start day as a period day.
- [x] Active-cycle days up to today are confirmed; days after the expected date are late days.
- [x] In `GHOST`, days from the start of the projected cycle containing today are projected and still marked late, matching the projected cycle day.
- [x] With no period end logged, the active cycle's later period days are projected.
- [x] Future days are projected and match the prediction's projections in each state.
- [x] No future days are projected while a "still late" answer is in effect.
- [x] Dates before the first logged cycle return nothing.
- [x] Ranges over 42 days, or with `from` after `to`, are rejected (400).
  - Covered by `CalendarDayServiceTest`, using the real `PredictionService` with mocked data (normal, `EXTENDED` with a logged end, `GHOST`, a "still late" answer, and no history), and by `CalendarDayControllerTest` (JSON shape; missing, unparseable, and too-long ranges).
- [ ] Calendar events are unaffected by any of the above.
  - The endpoint does not read or change calendar events, but no test checks the Calendar page yet.

## 6. Demo Sessions and Scenarios

### Isolation

- [x] Records created in one session are not visible from another session.
- [x] Lookups, updates, and deletions by ID cannot reach another session's records.
- [x] Requests without a valid session identifier are rejected.
  - All three on 2026-12-28 by `WorkspaceIsolationIntegrationTest`.
- [x] Visitor changes never modify template data.
- [x] Resetting a session restores the scenario's starting state.
- [x] Inactive sessions are deleted after the configured timeout, and active sessions are not.
  - `SessionExpiryIntegrationTest` (2026-12-29).
- [ ] Per-session data limits are enforced.

### Scenarios

- [x] Template day offsets are converted to dates relative to the session creation date.
- [x] The default regular-cycle scenario has enough completed cycles for weighted statistics and produces state `NORMAL`.
- [x] The Extended scenario produces state `EXTENDED`.
- [x] The Ghost scenario produces state `GHOST` with projections.
- [x] Each scenario produces the same results for the same fixed clock.
  - These and the template and reset checks above: `ScenarioIntegrationTest` (2026-12-29).

Extended and Ghost scenarios are covered by automated tests and used for documentation screenshots. They are not part of the main demo UI.

## 7. API and Frontend

- [x] Successful requests return the expected response structure.
  - `CycleLifecycleIntegrationTest` checks the prediction JSON from the real endpoint. On 2026-12-27, every field the frontend reads was compared with the backend's DTOs and entities (prediction, projections, calendar days, cycle history, symptom logs, calendar events, cycle setup), and every field in the frontend tests' mock responses is one the backend sends. Request bodies match the backend's request types.
- [x] Invalid requests are handled consistently.
  - Backend: all endpoints return `ProblemDetail` errors with 400, 404, or 409. Covered by the service tests and by `CycleHistoryControllerTest` and `CycleControllerTest`. Every page shows the backend's message (`apiClient.test.js` and the page tests).
- [x] Empty or missing data is handled gracefully.
  - With no cycle history: the Ghost prompt offers only a start (`GhostPrompt.test.jsx`) and the calendar offers logging a first start (`CalendarPage.test.jsx`); the backend falls back to the cycle setup (`PredictionServiceTest`), and undoing the only cycle leaves no history (`CycleLifecycleIntegrationTest`).
- [x] Loading and error states are usable.
  - Every page shows a loading message and load errors; actions show their errors where they happen (page, `DayPanel`, and `GhostPrompt` tests).
- [x] The frontend displays confirmed data and projections distinctly.
  - Calendar: the same phase colours for past and future days, fading only outside the shown month, and solid and dashed outlines for logged and estimated period days (`CalendarPage.test.jsx`). Dashboard and Nutrition: estimates are labelled.
- [x] Cycle calculations are not duplicated in frontend components.
  - `src/utils/phaseUtils.js` was removed; the calendar, Dashboard, and `PhaseTimeline` use backend values only.
- [x] Existing API consumers continue to work after changes.
  - The frontend is the only consumer; all its services use `apiClient.js` and match the current endpoints (2026-12-27 comparison above).
- [x] The Dashboard shows the projected phase as an estimate in `GHOST`, with the actual cycle day and days late.
  - `DashboardPage.test.jsx` covers `NORMAL`, `EXTENDED`, `GHOST`, a "still late" answer, and a load error, with mocked services.
- [x] The Ghost prompt asks for a missing period end before the new period start.
  - `GhostPrompt.test.jsx`, which also covers skipping the end, an end already logged, no cycle history, the "still late" answer, and a backend error.
- [x] `PhaseTimeline` stays within the bar on a late cycle.
  - `PhaseTimeline.test.jsx`, which also checks the phase segments against the backend's ovulation day.
- [x] Period actions are offered only for today and past dates.
- [x] Undoing a period start asks for confirmation.
  - Both covered by `DayPanel.test.jsx`.
- [ ] Backend error messages are shown on the page.
  - Shown on the Dashboard, Calendar, Nutrition page, Ghost prompt, and date panel (covered by their tests). Not yet on the setup page.

## 8. Nutrition Insights

Deferred; see `ROADMAP.md`.

- [ ] Existing hardcoded functionality is understood before replacement.
- [ ] Supported meal types are handled correctly.
- [ ] Missing optional context does not break generation.
- [ ] Cravings and dietary preferences are included only when provided.
- [ ] Generated output follows the expected structure.
- [ ] Unsupported or malformed output is handled safely.
- [ ] Provider timeouts and errors produce a useful fallback.
- [ ] Secrets remain server-side.
- [ ] Unnecessary personal data is not sent to the provider.
- [ ] Generated suggestions avoid unsupported medical claims.
- [ ] The UI distinguishes generated suggestions from confirmed facts.

## 9. Symptoms, Energy, and Analytics

- [x] Symptoms are associated with the correct recorded dates.
- [x] At most one energy rating is stored per day.
- [x] Incomplete history is handled.
- [x] Aggregations match known sample data.
- [x] Missing data does not produce misleading results.
- [x] Trends are described as associations rather than proven causes.
- [x] Only relevant user-authorized data is used.

## 10. Task Planner

- [ ] Tasks can be created, edited, and validated.
- [ ] Tasks and calendar events remain independent.
- [ ] Changing energy levels or tasks and regenerating produces an updated schedule.
- [ ] Generated tasks fit within available time.
- [ ] Deadlines and priority are handled consistently.
- [ ] Conflicting requirements are detected.
- [ ] Infeasible schedules produce a useful explanation or fallback.
- [ ] The scheduler handles incomplete task data.
- [ ] User-reported energy and preferences are respected.
- [ ] Cycle phase is treated as contextual, not as a guaranteed energy level.
- [ ] Optional symptom context does not break scheduling.
- [ ] Users can review and adjust the proposed schedule.

## 11. Persistence and Regression

- [x] Important records persist after application restart.
  - Observed in the browser check on 2026-12-26: cycle history logged in the development database was unchanged after a backend restart.
- [ ] Schema changes work with the configured database.
- [ ] Existing records remain valid after migrations.
- [ ] No future projections are stored as confirmed history.
- [ ] Existing cycle behavior still works after nutrition or scheduler changes.
- [ ] Frontend and backend builds succeed.
- [ ] No secrets or unintended files appear in the final diff.

## 12. Milestone Completion Record

For each milestone, record:

- Milestone:
- Expected behavior:
- Tests added or updated:
- Automated tests run:
- Build result:
- Manual checks performed:
- Known failures:
- Remaining limitations:
- Commit identifier:

Do not mark a test as passed if it was not run.

### Record: Milestone 1 (in progress) and cycle-start validation

- Milestone: Milestone 1 — Finish Historical Statistics (in progress); cycle-start date validation from Milestone 5, completed early. (Milestone names refer to the roadmap before its 2026-11-13 reorganization; both items are now in Milestone 1 — Correctness Foundations.)
- Expected behavior: Historical statistics follow the rules in Section 4. A period start is rejected when its date is missing or on or before the latest recorded cycle's start. A rejected start saves nothing. Completing the previous cycle and creating the next `ACTIVE` cycle happen in one transaction.
- Tests added or updated: `HistoricalStatisticsServiceTest` (7 cases, 9 runs); `CycleHistoryServiceTest` (5 cases).
- Automated tests run: `./mvnw test -Dtest='CycleHistoryServiceTest,HistoricalStatisticsServiceTest'` — 14 run, 0 failures, 0 errors, 0 skipped.
- Build result: Backend compiled as part of the test run. Frontend `npm run build` passed. `npm run lint` reports 6 errors that predate these changes.
- Manual checks performed: Read-only inspection of the `cycle_history` schema. All entity fields have matching columns, and `anomaly` is `boolean NOT NULL DEFAULT false`.
- Known failures: None in the tests that were run. `BackendApplicationTests.contextLoads` has not been run.
- Remaining limitations: Tests use mocked repositories, so the repository queries, the `@Transactional` rollback and the controller's HTTP 400 response are not verified. The command-line Java environment is not configured correctly (Java 8 on `PATH`, `JAVA_HOME` unset).
- Commit identifier: `f32cf0f`.

### Record: Milestone 1 — Correctness Foundations

- Milestone: Milestone 1 — Correctness Foundations.
- Expected behavior: Historical statistics follow the rules in Section 4. "Today" comes from an injected `Clock`. Tests run against `cyclescope_test`. Flyway migrations manage the schema and Hibernate only validates it. Symptom, calendar event, and cycle data dates are stored as dates and exchanged as `YYYY-MM-DD`. All endpoints validate requests and return 400, 404, or 409 `ProblemDetail` errors. CORS origins come from configuration.
- Tests added or updated: `HistoricalStatisticsServiceTest` (13 runs), `PredictionServiceTest` (4), `CycleHistoryRepositoryTest` (2), `SymptomLogRepositoryTest` (1), `CycleHistoryServiceTest` (14), `CycleServiceTest` (13 runs), `SymptomLogServiceTest` (12 runs), `CalendarEventServiceTest` (9), `CycleHistoryControllerTest` (7), `CycleControllerTest` (2), `CorsConfigTest` (2).
- Automated tests run: `./mvnw test` — 80 run, 0 failures, 0 errors, 0 skipped.
- Build result: Backend compiled as part of the test run. Frontend `npm run build` passed. `npm run lint` reports the 6 pre-existing errors only.
- Manual checks performed: Read-only verification of the development database before and after each migration: baselined at version 1 with data unchanged, then V2 converted all 5 date values as previewed. Development database backups: `cyclescope-2026-11-14-pre-flyway.dump` and `cyclescope-2026-11-14-pre-v2.dump` in `C:\Users\umaim\cyclescope-backups`. The application started successfully against the development database after each migration. No manual browser testing yet.
- Known failures: None.
- Remaining limitations: Frontend flows (symptom logging, calendar events, cycle setup) have not been tested in a browser since the date-format and validation changes. The frontend does not display backend error messages. The `@Transactional` rollback of period starts is not verified against a database. Creating a symptom or calendar event with an existing `id` overwrites that record (to be closed in Milestone 4). Mockito warns that its self-attaching agent will stop working in a future JDK.
- Commit identifier: Milestone 1 commits `b0fc195` through the CORS configuration commit.

### Record: Milestone 2 — Prediction States and Ghost Projections

- Milestone: Milestone 2 — Prediction States and Ghost Projections.
- Expected behavior: The rules in `PROJECT_SPEC.md` Section 4. `GET /api/prediction` returns `predictionState`, `expectedStartDate`, `ghostThresholdDate`, `projectedCycleDay`, `projectedPhase`, and `projections` in addition to the unchanged existing fields. A cycle completed with an actual length of at least the predicted length plus 15 days is flagged as anomalous. Prediction requests make no writes.
- Tests added or updated: `PredictionEngineTest` (23 runs, new), `PredictionServiceTest` (9), `PredictionControllerTest` (1, new), `CycleHistoryServiceTest` (17).
- Automated tests run: `./mvnw test` — 112 run, 0 failures, 0 errors, 0 skipped.
- Build result: Backend compiled as part of the test run. Frontend `npm run build` passed (no frontend changes).
- Manual checks performed: On 2026-12-23, started the backend against the development database (Flyway: schema up to date, no migration) and called `GET /api/prediction` once. Its single active cycle started 2026-08-01 with a predicted length of 29, so the response was `GHOST` on actual day 145, with expected date 2026-08-30, threshold 2026-09-14, projected cycle day 29, and projections starting 2026-11-25, 2026-12-24, 2027-01-22, and 2027-02-20. All values match a hand calculation. The cycle record was unchanged afterwards.
- Known failures: None.
- Remaining limitations: Service tests use mocked dependencies, so saving the anomaly flag is not verified against the database. The frontend ignores the new fields until Milestone 3. "Today" is the server's date, not the visitor's.
- Commit identifier: Milestone 2 commits `7e83b6a` through `4679c60`.

### Record: Milestone 3 — Cycle Frontend and Calendar

- Milestone: Milestone 3 — Cycle Frontend and Calendar.
- Expected behavior: The Milestone 3 rules in `PROJECT_SPEC.md` Section 4. The prediction response adds `cycleStartDate`, `daysLate`, `ovulationDay`, `ghostPromptDue`, `projectionsHidden`, `phasePeriodLength`, and `earliestNextStartDate`. New endpoints: `POST /api/cycle-history/{id}/still-late`, `DELETE /api/cycle-history/{id}`, `DELETE /api/cycle-history/{id}/end`, and `GET /api/calendar-days`; `POST /api/cycle-history/start` accepts `uncertain`. Period starts inside the current period or under 15 days after the cycle's start are rejected. The Dashboard, Ghost prompt, Nutrition page, calendar, and setup page show backend values and backend error messages only.
- Tests added or updated: Backend: `PredictionEngineTest`, `PredictionServiceTest`, `PredictionControllerTest`, `CycleHistoryServiceTest`, `CycleHistoryControllerTest`, `HistoricalStatisticsServiceTest`, `CycleHistoryRepositoryTest`, and the new `CalendarDayServiceTest`, `CalendarDayControllerTest`, and `CycleLifecycleIntegrationTest` (against the `cyclescope_test` database). Frontend (new test framework): `apiClient`, `dateUtils`, `displayPhase`, `NavBar`, `PhaseTimeline`, `GhostPrompt`, `DayPanel`, `NutritionPlate`, `DashboardPage`, `NutritionPage`, `CalendarPage`, and `InputPage`.
- Automated tests run: `./mvnw test` — 177 run, 0 failures, 0 errors, 0 skipped. `npm test` (from PowerShell) — 12 files, 64 tests, all passed.
- Build result: Backend compiled as part of the test run. Frontend `npm run build` passed. `npm run lint` reports no errors.
- Manual checks performed: On 2026-12-25, V3 was applied to the development database after a backup (`cyclescope-2026-12-25-pre-v3.dump`), and read-only prediction and calendar-day responses matched a hand calculation. On 2026-12-26, a browser check against the development database (backup: `cyclescope-2026-12-26-pre-ui-test.dump`) covered the Dashboard, Ghost prompt, Nutrition page, calendar, period logging, undo back to `GHOST`, "still late", clearing an end, and tasks. It led to one period line per state, showing the Ghost cycle from its start, and the period start rules. Data was kept after a backend restart. The test data was left in the development database at the user's request.
- Known failures: None.
- Remaining limitations: That a failure while creating the new cycle rolls back the previous cycle's completion is not verified. "Today" is the server's date, not the visitor's. Creating a symptom or calendar event with an existing `id` overwrites that record (Milestone 4). The frontend API base URL is hardcoded (Milestone 9). `npm audit` reports 20 vulnerabilities in existing dependencies. Vitest must be run from PowerShell; from Git Bash it fails with "failed to find the current suite".
- Commit identifier: Milestone 3 commits `0fd37fb` through the commit that adds this record.

### Record: Milestone 4 — Demo Workspace Isolation

- Milestone: Milestone 4 — Demo Workspace Isolation.
- Expected behavior: The Milestone 4 decisions in `ARCHITECTURE.md` Section 4.
- Tests added or updated: Backend: new `WorkspaceIsolationIntegrationTest`; `CycleHistoryRepositoryTest` checks that a workspace cannot have two active cycles, and `CorsConfigTest` checks the session header's preflight. Service, repository, and lifecycle tests use a workspace. Frontend: `apiClient.test.js` covers session creation, reuse, simultaneous first requests, and a failed creation.
- Automated tests run: 2026-12-28, backend — 207 run, 0 failures, 0 errors, 0 skipped. `npm test` (from PowerShell) — 12 files, 68 tests, all passed.
- Build result: Backend compiled as part of the test run. Frontend build passed. `npm run lint` reports no errors.
- Manual checks performed: On 2026-12-28, V4 was applied to the development database after a backup (`cyclescope-2026-12-28-pre-v4.dump`); all existing rows were unchanged. In headless Chrome against the real backend, each of two tabs created one session, a tab kept its session and its new task after a reload, and the task was not visible in the other tab. The check left four small test sessions in the development database.
- Known failures: None.
- Remaining limitations: A tab whose session no longer exists shows the backend's message but does not start a new session (Milestone 8). Sessions do not expire yet, and new sessions are empty (Milestone 5). Two simultaneous first saves of the cycle setup, or two simultaneous period starts, can make one request fail with 500 because of the new unique constraints. "Today" is the server's date, not the visitor's.

### Record: Milestone 5 — Demo Scenarios and Session Lifecycle

- Milestone: Milestone 5 — Demo Scenarios and Session Lifecycle.
- Expected behavior: The Milestone 5 decisions in `ARCHITECTURE.md` Section 4, and "today" from the visitor's time zone (Section 5).
- Tests added or updated: Backend: new `VisitorTimeZoneIntegrationTest`, `ScenarioIntegrationTest`, and `SessionExpiryIntegrationTest`; `WorkspaceIsolationIntegrationTest` covers the reset endpoint and `Cache-Control: no-store`. Frontend: `apiClient.test.js` covers the time zone header and replacing an expired session; new `SessionExpiredNotice.test.jsx`.
- Automated tests run: 2026-12-29, backend — 222 run, 0 failures, 0 errors, 0 skipped. `npm test` (from PowerShell) — 13 files, 73 tests, all passed.
- Build result: Backend compiled as part of the test run. Frontend build passed. `npm run lint` reports no errors.
- Manual checks performed: On 2026-12-29, V5 was applied to the development database after a backup (`cyclescope-2026-12-29-pre-v5.dump`); existing rows were unchanged. In headless Chrome, a new session opened on cycle day 12 with the scenario data, and reset restored a deleted event. Expiring a test session first caused an endless reload, because Chrome stored the 410 response and returned it for the new session. After API responses were sent with `no-store`, the tab started one new session, stayed on the same page, and showed the notice until it was dismissed. The clean-up job deleted only the expired session.
- Known failures: None.
- Remaining limitations: Browser caching is not simulated by the automated tests, which check only the `no-store` header. There is no reset button yet (Milestone 8). Two simultaneous period starts or first setup saves can still make one request fail with 500.

### Record: Milestone 6 — Symptoms, Daily Energy, and Patterns

- Milestone: Milestone 6 — Symptoms, Daily Energy, and Patterns.
- Expected behavior: The decisions in `PROJECT_SPEC.md` Section 7.
- Tests added or updated: Backend: new `PatternEngineTest` (made-up people with known patterns, and random people with a fixed seed) and `PatternServiceTest`; `ScenarioIntegrationTest` checks the exact patterns in the demo data; `WorkspaceIsolationIntegrationTest` covers energy logs and patterns. Frontend: new `DailyLog`, `EnergyCurve`, `FeelingSummary`, and `InsightsPage` tests; `DashboardPage`, `CalendarPage`, and `DayPanel` tests updated.
- Automated tests run: 2026-12-30, backend — 268 run, 0 failures, 0 errors, 0 skipped. `npm test` (from PowerShell) — 17 files, 105 tests, all passed.
- Build result: Backend compiled as part of the test run. Frontend build passed. `npm run lint` reports no errors.
- Manual checks performed: On 2026-12-30, V6 was applied to the development database after a backup (`cyclescope-2026-12-30-pre-v6.dump`). In headless Chrome against the real backend: energy and symptoms were saved, kept after a reload, and removed on the Dashboard and in the calendar; future dates did not offer them; the energy curve's marker for today matched the phase bar's; and the Insights page fitted windows 1366 and 600 pixels wide.
- Known failures: None. Two Dashboard tests failed when the computer was busy, because the page took longer than the 1 second Testing Library waits. The wait is now 5 seconds, and Vitest uses half of the processor's threads.
- Remaining limitations: The messages for steady energy and too little data were checked only by automated tests, because the demo data always has a pattern. The energy chart's hover values need a mouse; the Insights page has the same values in a table.
