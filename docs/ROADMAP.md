# CycleScope — Development Roadmap

## How to Use This Roadmap

- Work on one sub-milestone at a time.
- Mark a task complete only after its behavior has been implemented and appropriately verified.
- Update this roadmap when priorities or design decisions change.
- Record major decisions in `PROJECT_SPEC.md` or `ARCHITECTURE.md` when appropriate.
- Do not implement future milestones prematurely.

The roadmap targets the public portfolio demo described in `PROJECT_SPEC.md` Section 3. Milestones 1–3 improve the cycle features independently of the demo. Workspace scoping (Milestone 4) comes before energy and task data (Milestones 6–7) so new entities are workspace-scoped from the start.

## Milestone 0 — Baseline and Audit

- [x] Inspect repository structure and dependencies.
- [x] Inspect existing backend and frontend functionality.
  - Completed during demo planning on 2026-11-10. Findings are recorded in `ARCHITECTURE.md` Section 1.
- [x] Inspect existing tests and test commands.
  - Backend test framework and command are identified (`TESTING.md` Section 2). No frontend test framework exists; choosing one is deferred to Milestone 3.
- [x] Verify database schema and configuration.
  - Read-only checks of all four development tables (`cycle_history` on 2026-10-21; `symptom_log`, `calendar_event`, and `cycle_data` on 2026-11-13). No Flyway history table exists. All existing string dates are valid and convertible: `symptom_log.log_date` (3 rows) and `calendar_event.event_date` (1 row) use the `toDateString()` format, and `cycle_data.last_period` (1 row) uses `YYYY-MM-DD`.
- [x] Compare implementation against project documents.
- [x] Identify discrepancies, obsolete code, and unresolved issues.
  - Recorded in `ARCHITECTURE.md` Section 1.
- [x] Commit the `NavBar` import case fix in `src/App.jsx`.
  - Committed in `22f219a`. Required for builds on case-sensitive file systems such as Linux deployment hosts.
- [x] Configure the command-line Java environment.
  - Temurin JDK 21 installed and set as `JAVA_HOME` (see `TESTING.md` Section 2).
- [x] Establish a known-good Git checkpoint.
  - Commit `c91c368`: all 15 backend tests pass, including `contextLoads`, and the frontend builds. The 6 pre-existing lint errors are recorded in `TESTING.md` Section 2.
- [x] Finalize the handoff documents based on the audit.
  - Documentation rewritten for the public demo direction and reviewed (commit `55141d5`).

## Milestone 1 — Correctness Foundations

### Finish historical statistics
- [x] Verify `CycleHistory.anomaly` persistence.
  - `CycleHistoryRepositoryTest` saves `anomaly = true` and reads it back from the `cyclescope_test` database.
- [x] Test repository retrieval of completed cycles.
- [x] Test exclusion of anomalous cycles.
  - Tested for both cycle length and period length.
- [x] Test weighted cycle-length averages.
- [x] Test weighted period-length averages.
- [x] Test fallback with zero, one, and two eligible measurements.
- [x] Test three eligible measurements.
- [x] Test selection of the five most recent eligible measurements.
- [x] Test independent handling of missing cycle and period lengths.
- [x] Verify integration with `PredictionService`.
  - `PredictionServiceTest` verifies that predictions use the statistics service's cycle and period lengths (mocked) with a fixed clock.

### Foundations
- [x] Inject a `Clock` for the current date.
  - `ClockConfig` provides a system-default-zone `Clock`, used by `PredictionService` and `CycleService`. `PredictionEngine` does not read the date; passing "today" into new engine methods is part of Milestone 2. `CycleHistory` audit timestamps still use the system clock.
- [x] Create a separate `cyclescope_test` database and point automated tests at it.
  - `src/test/resources/application.properties` replaces the main configuration during tests.
- [x] Introduce Flyway migrations, baselining the existing development schema.
  - `V1__baseline.sql` reproduces the pre-Flyway schema. The development database was backed up to `C:\Users\umaim\cyclescope-backups\cyclescope-2026-11-14-pre-flyway.dump` and then baselined at version 1 without running V1; its data is unchanged. The test database is built by running V1. `ddl-auto` is now `validate` in both configurations.
- [x] Store `SymptomLog`, `CalendarEvent`, and `CycleData.lastPeriod` dates as `LocalDate` instead of strings, with a migration that converts existing rows.
  - `V2__convert_string_dates_to_date.sql` converted all 5 development rows correctly after a backup (`cyclescope-2026-11-14-pre-v2.dump`). The API now sends and returns symptom and calendar event dates as `YYYY-MM-DD`, and the Dashboard and Calendar pages were updated to match.
- [x] Add consistent request validation and error responses (400/404 instead of 500).
  - `ApiExceptionHandler` returns 400, 404, and 409 errors in `ProblemDetail` format for all endpoints (`ARCHITECTURE.md` Section 10). Missing records return 404, including updates and deletions.
- [x] Validate request data and date handling.
  - Period starts and ends (`TESTING.md` Section 3); cycle setup (cycle length 15–60, period length 1–15 and shorter than the cycle, last period required and not in the future); symptom logs (date required and not in the future, symptom required, intensity 1–5 when provided); calendar events (date and text required, any date allowed). Today is always accepted. Invalid cycle setup values are now rejected instead of being replaced with 28/5.
- [x] Replace per-controller `localhost` CORS annotations with environment-based configuration.
  - `CorsConfig` applies the `cyclescope.cors.allowed-origins` property (default `http://localhost:5173`, overridable with `CYCLESCOPE_CORS_ALLOWED_ORIGINS`) to all `/api/**` endpoints, including cycle history, which previously had no CORS configuration. The frontend API base URL is still hardcoded; that is part of Milestone 9.

## Milestone 2 — Prediction States and Ghost Projections

### Prediction state
- [x] Finalize prediction-state boundary rules.
  - Decided on 2026-12-23 (`PROJECT_SPEC.md` Section 4): `NORMAL` through the expected date, `EXTENDED` from the next day, `GHOST` from the expected date plus 15 days. Projections, DTO fields, and anomaly timing were decided at the same time.
- [x] Implement `NORMAL`, `EXTENDED`, and `GHOST`.
  - `PredictionEngine.determinePredictionState` calculates the state; `GET /api/prediction` returns it as `predictionState`, with `expectedStartDate` and `ghostThresholdDate`.
- [x] Keep prediction state separate from `CycleStatus`.
  - `PredictionState` is a separate enum that is never stored.
- [x] Implement the predicted-length-plus-15-day threshold.
  - `PredictionEngine.GHOST_EXTENSION_DAYS`.
- [x] Test the exact date boundaries (`TESTING.md` Section 5).
- [x] Mark a cycle anomalous when it is completed with an actual length of at least the predicted length plus 15 days.
  - `CycleHistoryService.recordPeriodStart` reads the predicted length before completing the active cycle and uses `PredictionEngine.reachesGhostThreshold`, the same comparison as the `GHOST` state. The unused `markCurrentCycleAsAnomaly()` was removed. Covered by `CycleHistoryServiceTest` with a mocked repository; not yet verified against the database.
- [x] Verify that prediction requests perform no database writes.
- [x] Verify that entering Ghost mode does not change actual lifecycle state.
  - `PredictionServiceTest` verifies that a Ghost prediction only reads the current cycle from `CycleHistoryService`, with mocked services. There is no HTTP-level test of `GET /api/prediction` yet.

### Ghost and ripple projections
- [x] Implement the projection data model and the new `CyclePredictionDTO` fields.
  - `ProjectedCycleDTO` (`startDate`, `periodEndDate`); `CyclePredictionDTO` adds `projectedCycleDay`, `projectedPhase`, and `projections`. `PredictionControllerTest` checks the JSON shape.
- [x] Return 3 future projected cycles in every state, with the `EXTENDED` projection moving forward daily.
- [x] Calculate the virtual pivot from actual start plus predicted length.
- [x] Generate hypothetical future cycle starts and period dates.
  - `PredictionEngine.calculateProjectedStartDates`; period end dates use the predicted period length.
- [x] Calculate projected cycle days and phases.
  - In `GHOST` only, from the projected cycle containing today (`PredictionEngine.calculateGhostCycleStartDate`).
- [x] Keep actual elapsed cycle day separate from projected cycle day.
- [x] Support multiple future projections.
- [x] Keep projections out of confirmed cycle history.
  - Projections are calculated on each request; prediction requests only read the current cycle.
- [x] Verify that a newly recorded actual start supersedes projections.
  - Predictions are recalculated from the active cycle on every request; `PredictionServiceTest` checks that a cycle starting today gives a fresh `NORMAL` timeline.

## Milestone 3 — Cycle Frontend and Calendar

### Decisions
- [x] Audit current cycle-related UI and API integration.
  - Completed on 2026-12-25. Findings are the known gaps in `ARCHITECTURE.md` Section 1. The Dashboard also ignores every Milestone 2 field, and `PhaseTimeline`'s marker runs past the end of the bar on a late cycle.
- [x] Decide the calendar data, Ghost phase display, "still late" answer, uncertain start dates, corrections, and frontend test framework.
  - Decided on 2026-12-25 (`PROJECT_SPEC.md` Section 4, `ARCHITECTURE.md` Sections 3 and 7).

### Backend
- [x] Add `cycleStartDate`, `daysLate`, and `ovulationDay` to the prediction response.
  - Calculated by `PredictionEngine.calculateDaysLate` and `calculateOvulationDayIndex`; `ovulationDay` is 1-based, like `cycleDay`. Covered by `PredictionEngineTest`, `PredictionServiceTest`, and `PredictionControllerTest`.
- [x] Add the `late_confirmed_on` and `start_date_uncertain` columns with a migration.
  - `V3__add_late_answer_and_uncertain_start.sql`; persistence is covered by `CycleHistoryRepositoryTest`. Applied to the development database on 2026-12-25 after a backup (`cyclescope-2026-12-25-pre-v3.dump`); its one cycle was unchanged and received the defaults.
- [x] Record a "still late" answer, and return `ghostPromptDue` and `projectionsHidden`.
  - `POST /api/cycle-history/{id}/still-late`; the rule is `PredictionEngine.isStillLateAnswerInEffect`. Covered by `CycleHistoryServiceTest`, `CycleHistoryControllerTest`, `PredictionEngineTest`, and `PredictionServiceTest` with mocked dependencies. With no cycle history, the prompt can be due but there is no cycle to store an answer on, so the frontend offers only logging a period start.
- [x] Accept "I am unsure about this date" when logging a period start, and give half weight to dependent measurements in historical statistics.
  - Optional `uncertain` in the `POST /api/cycle-history/start` body, stored as `startDateUncertain` on the new cycle. `HistoricalStatisticsService` looks up the next cycle's start among completed cycles and the active cycle. Covered by `HistoricalStatisticsServiceTest`, `CycleHistoryServiceTest`, and `CycleHistoryControllerTest` with mocked dependencies.
- [x] Undo the latest period start (reopening the previous cycle) and clear the active cycle's period end.
  - `DELETE /api/cycle-history/{id}` and `DELETE /api/cycle-history/{id}/end`, active cycle only. Covered by `CycleHistoryServiceTest` and `CycleHistoryControllerTest` with a mocked repository, and against the test database by `CycleLifecycleIntegrationTest` (2026-12-27).
- [x] Add `GET /api/calendar-days` with confirmed, projected, and late days.
  - `CalendarDayService` builds each day from cycle history and `PredictionService`, using `PredictionEngine.calculatePhase`. Each entry has `date`, `phase`, `phaseProjected`, `periodDay`, `periodProjected`, and `lateDay`. Covered by `CalendarDayServiceTest` (real `PredictionService`, mocked data) and `CalendarDayControllerTest`. On 2026-12-25, a read-only check against the development database (one active cycle from 2026-08-01, predicted lengths 29 and 7, so `GHOST` on day 146 (0-based), 117 days late) returned prediction and calendar-day values matching a hand calculation; the cycle record was unchanged.

### Frontend
- [x] Add Vitest and React Testing Library, and an `npm test` script.
  - With jsdom; first tests for `toIsoDate` and `NavBar` (`TESTING.md` Section 2).
- [x] Add a shared fetch helper that shows backend error messages, and handle loading, empty, and error states.
  - `src/services/apiClient.js` throws an `ApiError` with the backend's `ProblemDetail` message, and all services use it (`apiClient.test.js`). Every page shows a loading state and the backend's error messages. The setup page was the last, on 2026-12-27: a rejected save now shows the message and stays on the page (`InputPage.test.jsx`). With no cycle history, the Dashboard and Ghost prompt offer logging a first period start.
- [x] Dashboard: show the confirmed cycle start, prediction state, days late, and the `GHOST` phase display; fix `PhaseTimeline` on late cycles and use the backend's ovulation day.
  - The Dashboard now uses only the prediction (no longer `CycleData`), shows load and symptom errors, and passes the estimated phase to the nutrition plate in `GHOST`. `PhaseTimeline` uses `ovulationDay` and `phasePeriodLength` from the backend and keeps its marker inside the bar. Covered by `DashboardPage.test.jsx` and `PhaseTimeline.test.jsx` with mocked services. Checked in a browser on 2026-12-26 against the development database (`GHOST`); this led to showing one period line per state.
- [x] Dashboard: show the Ghost prompt, asking for a missing period end before the new period start.
  - `GhostPrompt` appears while `ghostPromptDue` is true. "It's still late" records the answer; "It started, I didn't log it" asks for the late cycle's period end (with "Skip, I don't remember") and then the new start (with "I am unsure about this date"). With no cycle history, only logging a start is offered. The Dashboard reloads the prediction after saving. Covered by `GhostPrompt.test.jsx` and `DashboardPage.test.jsx` with mocked services. Checked in a browser on 2026-12-26 together with the calendar.
- [x] Nutrition: use the projected phase in `GHOST`, labelled as an estimate.
  - The Dashboard and Nutrition page choose the phase with the same helper (`src/utils/displayPhase.js`). The Nutrition page also shows loading errors. Covered by `NutritionPage.test.jsx` and `displayPhase.test.js` with mocked services.
- [x] Calendar: use `GET /api/calendar-days`, add month navigation, and show projected days with lighter colours and dashed period outlines; remove `src/utils/phaseUtils.js`.
  - The lighter colours were removed on 2026-12-29 (`PROJECT_SPEC.md` Section 4).
  - One request per month grid (42 days). Navigation runs from the month of the first logged cycle to the month of the last projected period end. Covered by `CalendarPage.test.jsx` with mocked services. Checked in a browser on 2026-12-26 against the development database.
  - While a "still late" answer is in effect, show a note explaining that no estimates are shown (decided on 2026-12-25).
- [x] Calendar: tap a date to log a period start (with "I am unsure about this date") or end, or add a calendar event; undo the latest start and clear the period end.
  - `DayPanel`: undo appears on the active cycle's start date (with confirmation), and clear on its end date. Covered by `DayPanel.test.jsx`. Checked in a browser on 2026-12-26: logging a start inside the current period was possible, which led to the period start rules (`PROJECT_SPEC.md` Section 4); after the fix, logging, undo back to `GHOST`, "still late", clearing an end, and tasks all behaved as expected. The test data was kept in the development database at the user's request (pre-test backup: `cyclescope-2026-12-26-pre-ui-test.dump`).
- [x] Dashboard: add a "Log period" button that opens the calendar with today selected.
  - Links to `/calendar?date=<today>`.
- [x] Fix the pre-existing lint errors in files that are changed.
  - The three in `PhaseTimeline.jsx`, `CalendarPage.jsx`, and `DashboardPage.jsx` went with those rewrites; the three in `NutritionPlate.jsx` were fixed on 2026-12-27, with the phase-change reset moved out of an effect (`NutritionPlate.test.jsx`). `npm run lint` reports no errors.
- [x] Test frontend behavior against backend responses.
  - Page and component tests use mocked responses whose fields were checked against the backend's DTOs on 2026-12-27 (`TESTING.md` Section 7); the browser check on 2026-12-26 ran the frontend against the real backend.

### Cycle feature hardening
- [x] Test lifecycle transitions.
  - Covered by service-level unit tests with a mocked repository, and on 2026-12-27 by `CycleLifecycleIntegrationTest`: start, end, next start, undo, and clear end through the HTTP endpoints against the `cyclescope_test` database, with calendar events unchanged (`TESTING.md` Sections 2 and 3).
- [x] Test early and late actual starts.
  - `CycleLifecycleIntegrationTest`: an early start replaces the projection, a late cycle stays `ACTIVE`, and starts inside the current period or under 15 days are rejected.
- [x] Test period-end handling.
  - Service and controller tests with mocked dependencies (`TESTING.md` Section 3).
- [x] Test historical statistics and anomaly behavior.
  - Unit tests in `HistoricalStatisticsServiceTest` and `CycleHistoryServiceTest`; against the database, `CycleLifecycleIntegrationTest` checks the anomaly boundary (42 and 43 days), that undo clears the flag, and that an anomalous cycle is left out of the next prediction.
- [x] Verify database persistence across restarts.
  - During the browser check on 2026-12-26, the period start logged on 2026-12-24 in the development database was still there after the backend was restarted with the period start rules, and the Dashboard and calendar showed it.
- [x] Remove obsolete code only after confirming it is unused.
  - On 2026-12-27, removed `src/components/forms/CycleForm.jsx` (a placeholder) and `src/components/nutrition/NutritionList.jsx` (replaced by `NutritionPlate`); neither was imported anywhere. Kept: `CycleHistory.predictionErrorDays` and `confidence`, which are database columns and planned for showing prediction accuracy (Optional Improvements), and the unused `findByEventDate` and `findByLogDate` repository queries, which are harmless.
- [x] Review the complete cycle feature for regressions.
  - Reviewed on 2026-12-27: frontend and backend field names and request bodies match, the frontend calculates no cycle values, docs no longer describe fixed gaps, and a calendar test for no cycle history was added. All automated tests pass (`TESTING.md` Section 12).

## Milestone 4 — Demo Workspace Isolation

Decisions are recorded in `ARCHITECTURE.md` Section 4 (2026-12-28). Basic session creation and the frontend header were moved here from Milestones 5 and 8, so the app keeps working in the browser once the backend requires a session.

- [x] Add a demo session record and a workspace identifier to every visitor-modifiable entity.
  - `V4__add_demo_sessions_and_workspaces.sql`, applied to the test and development databases on 2026-12-28. The development database was backed up first (`cyclescope-2026-12-28-pre-v4.dump`); its existing rows were unchanged and are in workspace 1.
- [x] Add a basic endpoint that creates an empty demo session.
  - `POST /api/demo-sessions` returns the session's `token`.
- [x] Resolve and validate the demo session from the request header before controllers run.
  - `WorkspaceInterceptor` reads `X-Demo-Session` and sets `CurrentWorkspace` for the request.
- [x] Scope every repository query to the current workspace, including lookups and deletions by ID.
- [x] Enforce at most one `ACTIVE` cycle and one cycle setup record per workspace.
- [x] Prevent create requests from overwriting an existing record by `id`.
  - `SymptomLogRequest` and `CalendarEventRequest` have no `id`.
- [x] Create a demo session on first load, store its identifier in `sessionStorage`, and send it with every API request.
  - `src/services/apiClient.js`. Simultaneous first requests share one session. Recovering from an expired session is part of Milestone 8.
- [x] Test that sessions cannot read or modify each other's records.
  - `WorkspaceIsolationIntegrationTest`, through the HTTP endpoints against the `cyclescope_test` database.

## Milestone 5 — Demo Scenarios and Session Lifecycle

Decisions are recorded in `ARCHITECTURE.md` Section 4 (2026-12-29). Recovering from an expired session was moved here from Milestone 8.

- [x] Use the visitor's time zone for "today".
  - `VisitorClock` and the `X-Time-Zone` header; `VisitorTimeZoneIntegrationTest`.
- [x] Define the fictional scenario template data model using day offsets.
- [x] Seed the default regular-cycle scenario, including enough completed cycles for weighted statistics.
- [x] Fill new demo sessions from the default scenario, and reset sessions.
  - `DemoSessionService` and `ScenarioRepository`; `ScenarioIntegrationTest`.
- [x] Expire inactive sessions.
- [x] Delete inactive sessions with a scheduled job.
  - `ExpiredSessionCleanup`; both covered by `SessionExpiryIntegrationTest`.
- [x] Start a new session automatically when a tab's session has expired, and tell the visitor.
- [x] Seed Extended and Ghost scenarios for automated tests and documentation screenshots.
  - Decided: these are not exposed in the main demo UI for now.
- [x] Test that every scenario produces the expected cycle day and prediction state for a fixed clock.

## Milestone 6 — Symptoms, Daily Energy, and Patterns

Decisions are recorded in `PROJECT_SPEC.md` Section 7 (2026-12-30).

- [x] Audit existing symptom tracking.
  - Symptoms are logged on the Dashboard for today only. The backend accepts any text up to 255 characters as a symptom.
- [x] Stop a logged period end from being replaced by accident, and limit periods to 15 days.
- [x] Accept only listed symptoms, including the positive options, in the backend.
  - `SymptomOption`, and `GET /api/symptoms/options` for the frontend.
- [x] Add daily energy logging in the backend.
  - `GET /api/energy-logs`, and `PUT` and `DELETE /api/energy-logs/{date}` (V6).
- [x] Include fictional energy and positive symptom history in the demo scenario, with some missing days and exceptions.
  - Negative symptoms were added in Milestone 5.
- [x] Log energy and symptoms on the Dashboard and in the calendar's day panel.
  - Both use the `DailyLog` component and the `useDailyLogs` hook. The calendar offers it for today and past dates. Checked in Chrome against the real backend on 2026-12-30.
- [x] Find energy and symptom patterns by cycle day.
  - `PatternEngine`, and `GET /api/patterns` for the Dashboard and the Insights page.
- [x] Test the patterns with made-up people: hard days 1–2, hard days 3–5, a mid-cycle low, no pattern, and too little data.
- [x] Show the energy curve and the person's own pattern on the Dashboard, with general information as the fallback.
  - `EnergyCurve` and `FeelingSummary`. The patterns reload after energy, a symptom, or an answer to the Ghost prompt is logged on the Dashboard. Checked in Chrome on 2026-12-30.
- [x] Add the Insights page.
  - `/insights`: a larger energy chart with each rating, the usual days of each symptom, and the number of cycles behind each pattern. Checked in Chrome on 2026-12-30.
- [x] Avoid presenting correlations as proof of causation.
  - The Dashboard says "usually", and the Insights page says that patterns are not proof of a cause.

## Milestone 7 — Task Planner

### Requirements and design
- [ ] Audit existing scheduler functionality.
  - No planner code exists. The Calendar page's task input creates `CalendarEvent` records, which remain a separate concept from `Task`.
- [ ] Define task fields and validation.
- [ ] Define deadlines, duration, priority, and complexity.
- [ ] Define user availability and schedule horizon.
- [ ] Decide how daily energy and availability feed into scheduling.
- [ ] Decide which cycle and symptom signals are useful.
  - The order of priority is decided (`PROJECT_SPEC.md` Section 6).
- [ ] Compare simple rule/scoring approaches with alternatives.
- [ ] Design the planner UI.

### Implementation
- [ ] Implement task creation and editing.
- [ ] Implement schedule generation.
- [ ] Respect availability and deadlines.
- [ ] Handle conflicting or infeasible requirements.
- [ ] Explain or expose useful reasons for task placement.
- [ ] Allow users to review and adjust suggestions.
- [ ] Allow visitors to change energy levels and tasks and regenerate the schedule.
- [ ] Integrate optional cycle and symptom context.
- [ ] Include fictional sample tasks in the demo scenario.
- [ ] Test schedule boundaries, conflicts, and insufficient availability.

## Milestone 8 — Demo Frontend Experience

- [ ] Add a reset control.
- [ ] Show that all data is fictional and that the demo is not medical advice.
  - Design one compact approach for all such notes, including general phase information and estimates, instead of a disclaimer on each card.
- [ ] Handle backend start-up delays and errors.

## Milestone 9 — Deployment and Release

- [ ] Review environment configuration.
- [ ] Verify production database setup and migration strategy.
- [ ] Configure backend deployment.
- [ ] Configure frontend production API URL.
- [ ] Configure secure CORS and secrets.
- [ ] Add per-session data limits, request size limits, and session-creation rate limiting.
- [ ] Disable SQL and request logging that could expose visitor input.
- [ ] Build and deploy frontend and backend.
- [ ] Test production API connectivity.
- [ ] Test persistence and key user flows in production.
- [ ] Verify session isolation, reset, and expiry in production.
- [ ] Capture Extended and Ghost scenario screenshots for documentation.
- [ ] Update README with setup and deployment instructions.
- [ ] Review privacy and security considerations.

## Deferred — Nutrition Insights

Not scheduled. The demo uses the existing hardcoded nutrition content. Revisit after Milestone 9.

### Discovery and design
- [ ] Audit existing hardcoded insights and nutrition data.
- [ ] Identify current user inputs and UI behavior.
- [ ] Define supported meal types and craving inputs.
- [ ] Define the structure of curated nutrition knowledge.
- [ ] Decide what contextual data is necessary.
- [ ] Evaluate an external AI provider and its privacy implications.

### Implementation
- [ ] Create or adapt the nutrition data model.
- [ ] Build a backend context-assembly component.
- [ ] Implement provider integration securely.
- [ ] Design prompts around supplied, curated information.
- [ ] Validate generated output.
- [ ] Integrate generated insights into the existing UI.
- [ ] Preserve a useful fallback if the provider fails.
- [ ] Add tests for missing inputs, invalid outputs, and provider errors.
- [ ] Review nutrition claims and user-facing wording.

## Optional Improvements

Not required for the demo. Consider only after the required milestones.

- Expose the Extended and Ghost scenarios in the demo UI.
- Save ("pin") a generated schedule.
- Show prediction accuracy using `CycleHistory.predictionErrorDays`.
- Explain which cycles a prediction was calculated from.
- Add a date-simulation control for exploring future dates.
- Add browser-based end-to-end smoke tests.
