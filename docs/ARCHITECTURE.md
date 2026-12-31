# CycleScope — Architecture

## 1. Current Technology

- React + Vite + JavaScript frontend.
- Spring Boot + Java backend.
- Spring Data JPA / Hibernate persistence.
- PostgreSQL database.

Claude must inspect the actual repository to verify the current package structure, controllers, services, entities, repositories, routes, API contracts, and configuration.

### Current data flow

React pages call the backend through `fetch` wrappers in `src/services/`. Controllers delegate to services, services use Spring Data JPA repositories, and Hibernate maps entities to PostgreSQL. Predictions are calculated on each request by `PredictionService` and `PredictionEngine` and are not stored. Energy and symptom patterns (`GET /api/patterns`) work the same way: `PatternService` loads the history and the pure class `PatternEngine` finds the patterns.

### Known gaps in the current implementation

Verified by inspecting the code on 2026-11-10. These describe the current state, not the target design. Remove an item once it is resolved.

- There is no task or planner code.
- The frontend API URLs are hardcoded to `http://localhost:8080`. Allowed CORS origins are configurable (Section 11).
- The `cycle_history.status` check constraint still allows values from an earlier version of `CycleStatus` (such as `PREDICTED`). It is harmless because `ACTIVE` and `COMPLETED` are allowed, and is preserved in `V1__baseline.sql`. Removing the outdated values needs a new migration.

## 2. Intended Backend Structure

The intended dependency direction is:

`Frontend → REST Controllers → Services → Domain calculations / repositories → Database`

This is a conceptual guide, not permission to reorganize existing packages.

### Controllers

Responsibilities:
- Accept HTTP requests.
- Validate or delegate request validation.
- Invoke services.
- Return API responses.

Controllers should not contain cycle calculations or complex business rules.

### Services

Responsibilities:
- Coordinate application workflows.
- Apply lifecycle and business rules.
- Access repositories through appropriate service-layer boundaries.
- Coordinate prediction and analytics components.

### PredictionEngine

Responsibilities:
- Perform deterministic calculations.
- Calculate cycle-day indices, phases, and dates from supplied inputs.
- Determine prediction state, the virtual pivot, and projections once implemented.

It should remain independent of database access and application state. It should receive the current date as an input rather than reading the system clock.

### HistoricalStatisticsService

Responsibilities:
- Retrieve completed cycles.
- Exclude anomalous cycles.
- Select eligible historical measurements.
- Calculate weighted averages.
- Use configured fallback values when insufficient history exists.

### PredictionService

Responsibilities:
- Coordinate the prediction process.
- Select appropriate prediction inputs.
- Determine prediction state once that behavior is implemented.
- Return prediction data through an appropriate DTO.

Do not place all prediction, persistence, statistics, and projection logic into one class.

## 3. Confirmed Data vs. Projections

`CycleHistory` is the source of confirmed cycle records.

`CycleData` holds configured fallback values and onboarding information. Verify how its fields are currently populated and used before changing their meaning.

Future projections are derived data. They must not be persisted as confirmed cycle records.

A prediction DTO may expose both actual information and hypothetical projections, but it must distinguish them clearly. Extend existing DTOs additively where practical so current consumers keep working.

Prediction state is derived on each request and is never stored. Anomaly flags are written only when a cycle is completed (see `PROJECT_SPEC.md` Section 4), so prediction requests remain read-only.

**Status: implemented (Milestone 2) and used by the frontend (Milestone 3).** The state rules, projections, and new `CyclePredictionDTO` fields are specified in `PROJECT_SPEC.md` Section 4. The division of work:

- `PredictionEngine` calculates the prediction state, the Ghost threshold comparison, projected cycles, and the projected cycle day and phase from supplied inputs, including today's date. The same threshold function is used for the `GHOST` state and for anomaly marking.
- `PredictionService` gathers the inputs and builds the DTO. It performs no writes.
- `CycleHistoryService.recordPeriodStart` gets the predicted cycle length from `HistoricalStatisticsService` before completing the active cycle and sets the anomaly flag through the engine's threshold function.

**Milestone 3 additions (implemented).** Rules are in `PROJECT_SPEC.md` Section 4.

- Calendar days come from a new `GET /api/calendar-days` endpoint. Its service reads cycle history and the prediction and uses `PredictionEngine` for phases, so the frontend calculates nothing.
- The "still late" answer (`late_confirmed_on`) and `start_date_uncertain` are new nullable or defaulted `cycle_history` columns, added by a new migration. They are visitor input, not derived prediction state. `PredictionService` reads `late_confirmed_on` to decide `ghostPromptDue` and `projectionsHidden`, and still makes no writes.
- `HistoricalStatisticsService` multiplies the recency weight by one half for measurements that depend on an uncertain start date.
- New `CycleHistoryController` actions: record a "still late" answer, undo the latest period start, and clear the active cycle's period end. All of them act only on the active cycle and return 409 otherwise. Undoing a start deletes one row, the active cycle, and is the only visitor-triggered deletion of cycle history.

## 4. Demo Sessions and Data Isolation

**Status: partly implemented.** The backend creates sessions, requires the `X-Demo-Session` header, and scopes all visitor data (Milestone 4), and the frontend creates a session per tab and sends the header. New sessions start with the `REGULAR` scenario, can be reset, and expire (Milestone 5).

### Workspace scoping

- Every record a visitor can create or change belongs to a **workspace**. Each demo session owns exactly one workspace.
- Visitor data is stored in the existing PostgreSQL tables with a workspace identifier column, rather than in per-session schemas, in-memory stores, or the browser.
- Every repository query that reads or writes visitor data must be scoped to the current workspace, including lookups and deletions by ID, so one session can never read or change another session's records.
- Database constraints enforce per-workspace rules where practical, such as at most one `ACTIVE` cycle per workspace.

### Milestone 4 decisions

Decided on 2026-12-28:

- One `demo_session` table represents both the session and its workspace. Its internal `id` is what `workspace_id` columns reference; its separate random `token` is the identifier the browser sends. The internal ID is never returned by the API.
- Scoping uses explicit repository queries that take the workspace ID, not a hidden Hibernate filter, so it can be reviewed and tested.
- A missing or malformed session identifier returns 400. An unknown or expired one returns 410, so the frontend can tell it apart from a missing record (404).
- Basic session creation and the frontend header are part of Milestone 4, so the app keeps working in the browser. New sessions started empty until Milestone 5 added scenario templates.
- Rows that existed before workspaces are assigned to one workspace of their own (the "legacy" workspace) by the migration. Databases with no such rows do not get one.
- Requests to create symptoms and calendar events use request objects without an `id`, so they cannot overwrite an existing record.

### Milestone 5 decisions

Decided on 2026-12-29:

- The default scenario has 6 completed cycles of 28, 29, 27, 30, 28, and 29 days, with period lengths of 5, 5, 4, 5, 6, and 5 days, and an active cycle that started 11 days before the session (cycle day 12). It also has calendar events and symptoms in every cycle, strongest on days 1 and 2 of a period and milder towards its end.
- `Scenario` names the templates and `ScenarioRepository` copies one into a workspace with SQL. The templates are `scenario`, `scenario_cycle`, `scenario_symptom`, and `scenario_calendar_event` (V5). Once V5 is applied, changing the fictional data needs a new migration.
- Reset is an endpoint (`POST /api/demo-sessions/reset`) that restores the starting data and keeps the same session. Its button is part of Milestone 8.
- A session expires after 24 hours without activity: requests then return 410, and an hourly job (`ExpiredSessionCleanup`) deletes the session, and the database deletes its data with it. Activity is recorded at most every 5 minutes, so a session can expire up to 5 minutes early. This is the only write a read request can cause. The times are `cyclescope.session.*` properties.
- When a tab's session has expired, the frontend starts a new session, reloads the page, and says so. It does not repeat a save that failed. This was moved from Milestone 8. If the new session is rejected within a minute, it shows the error instead of reloading again.
- API responses are sent with `Cache-Control: no-store`. The same URL returns different data for each session, and Chrome would otherwise store a 410 and return it for the new session.
- The workspace that holds the pre-V4 development rows is not exempt from expiry.

### Demo session lifecycle

1. The frontend asks the backend to create a demo session and stores the returned identifier in `sessionStorage`.
2. The frontend sends the identifier with every API request in a request header. The backend validates it and resolves the workspace before controllers run, so controllers stay thin.
3. Creating a session copies a scenario template into a new workspace.
4. Resetting a session discards its workspace data and copies the template again.
5. A scheduled backend job deletes sessions that have been inactive longer than the configured timeout.

The session identifier is a random, unguessable value. It isolates visitors' fictional data; it is not authentication.

### Scenario templates

- Fictional starting data is stored in PostgreSQL as read-only template data, loaded by a database migration rather than edited by hand.
- Template dates are stored as **day offsets** relative to the session creation date (for example, a cycle starting 66 days before the session starts). Offsets are converted to real dates when a session is created.
- Each scenario has a key. The default demo scenario is a regular cycle. Additional scenarios for Extended and Ghost cycles (and possibly limited history) are used for automated tests and documentation screenshots, not in the main demo UI.
- Visitors never read or write template rows directly.

## 5. Date Handling

**Status: agreed direction, partly implemented.**

- "Today" is the visitor's local date. The frontend sends the browser's IANA time zone in the `X-Time-Zone` header with every request, `TimeZoneInterceptor` passes it to the request-scoped `VisitorClock`, and services call `VisitorClock.today()`. A missing or unknown time zone falls back to UTC. Only the time zone comes from the browser; date calculations stay in the backend. Implemented on 2026-12-29.
- `VisitorClock` reads the time from an injected `java.time.Clock` (provided by `ClockConfig`), so tests can use a fixed clock. Do not call `LocalDate.now()` in date-dependent code.
- Dates that are stored or compared use `LocalDate`, not display strings. Implemented for all current entities. The API exchanges dates as `YYYY-MM-DD`; the frontend formats the browser's local date with `toIsoDate()` in `src/utils/dateUtils.js`.
- The Calendar page should get per-day cycle information (phase, confirmed or projected period days, and late days) from a backend endpoint instead of calculating it in the frontend. Decided for Milestone 3: `GET /api/calendar-days?from=…&to=…`, at most 42 days per request (Section 3).

## 6. Database and Entity Changes

Before modifying entities or schema:

1. Inspect the entity and existing database schema.
2. Check the Hibernate schema-generation configuration.
3. Determine whether a migration is needed.
4. Consider existing user data and backward compatibility.
5. Test the change against a development database.

Never assume that editing a Java entity automatically updates every existing database. Never truncate or delete user data to work around a schema issue.

Deleting expired demo sessions through the documented session lifecycle is expected behavior and is not a destructive operation in this sense; any other bulk deletion still requires approval.

### Migrations and databases

- Flyway versioned migrations in `backend/src/main/resources/db/migration` manage the schema and will hold template seed data. Hibernate uses `ddl-auto=validate` and never changes the schema.
- Make every schema change by adding a new `V<n>__<description>.sql` migration. Never edit a migration that has already been applied to a database.
- `V1__baseline.sql` reproduces the schema that `ddl-auto=update` had created. The development database was baselined at version 1 (`spring.flyway.baseline-on-migrate`), so V1 never ran against it; new, empty databases run V1.
- Back up the development database before a migration modifies its data. The pre-Flyway backup is `C:\Users\umaim\cyclescope-backups\cyclescope-2026-11-14-pre-flyway.dump`.
- Automated tests use a separate local `cyclescope_test` database, so test runs never change the development database. `src/test/resources/application.properties` replaces the main configuration on the test classpath, and Flyway builds the test schema with the same migrations.
- Existing development data is test data. Valid values are converted by migrations. Recreating the development database may be proposed if a clean migration proves difficult, but nothing is deleted or reset without explicit approval.

## 7. Frontend Responsibilities

The frontend should:
- Collect user input.
- Call backend APIs.
- Display confirmed history and predictions distinctly.
- Render nutrition insights and schedules.
- Handle loading, empty, and error states.
- Create, store, send, and reset the demo session identifier.
- Indicate that all demo data is fictional and not medical advice.

The frontend should not independently recalculate cycle day, phase, Ghost thresholds, historical averages, energy patterns, or schedules when those are backend responsibilities.

Decided for Milestone 3:

- API calls go through a small shared fetch helper that checks each response and shows the backend's `ProblemDetail` `detail` message on the page. It also creates the tab's demo session and sends its header (Milestone 4).
- Frontend tests use Vitest and React Testing Library (development dependencies only), run with `npm test`.

Inspect existing components and API calls before changing the frontend.

## 8. Nutrition Architecture Direction

The potential future flow is:

`User inputs + cycle context → Context builder → Curated nutrition data → AI generation → Output validation → UI`

This is a proposed direction, not an implemented architecture. It is deferred and not scheduled in the current roadmap.

Keep provider-specific calls behind a backend boundary so that the provider can be changed without rewriting the frontend or core cycle logic.

## 9. Scheduler Architecture Direction

The potential future flow is:

`Tasks + availability + daily energy + optional cycle/symptom patterns → Scheduling logic → Proposed schedule → UI`

This is a proposed direction, not an implemented architecture.

- Keep the scheduling algorithm replaceable. Avoid tying the task data model to a specific algorithm before requirements are established.
- Following the existing pattern, pure calculation logic (scheduling and pattern calculations) should be separated from services that load data, in the same way `PredictionEngine` is separated from `PredictionService`.
- Projected cycle days for future dates come from the prediction components, not from a separate calculation in the scheduler.
- `Task` and `CalendarEvent` remain separate entities.
- Tasks and daily energy logs are workspace-scoped like all other visitor data.

## 10. API Contracts

Before changing an API:
- Locate its controller, DTOs, service, and frontend caller.
- Identify existing consumers.
- Preserve compatibility when practical.
- Update related tests and frontend usage together.
- Document any intentional breaking change.

### Error responses

- Services throw `InvalidRequestException` (400), `NotFoundException` (404), `ConflictException` (409), or `SessionExpiredException` (410) from `backend.exception`. `ApiExceptionHandler` converts them, and Spring's own request errors such as malformed JSON or unparseable dates, into `ProblemDetail` responses (`application/problem+json`) with a human-readable `detail` message.
- Validation and business rules live in services, not in annotations, because most rules compare fields with each other or with today's date.
- Requests for a record that does not exist return 404, including `GET` requests.

## 11. Dependency and Security Rules

- Do not add libraries without a clear reason.
- Do not place secrets in source code or frontend environment variables exposed to the browser.
- Keep external AI credentials on the backend.
- Avoid sending unnecessary user data to external services.
- Do not log sensitive cycle or symptom information unnecessarily, including request bodies and SQL parameter values in deployed environments.
- Configure allowed CORS origins and the frontend API base URL per environment instead of hardcoding `localhost`. CORS origins are implemented through `CorsConfig` and the `cyclescope.cors.allowed-origins` property; do not add `@CrossOrigin` to individual controllers.
- Validate request data and limit request sizes and per-session record counts so the public demo cannot be used to fill the database.
- Rate-limit demo session creation.

## 12. Architecture Changes

The architecture may evolve when implementation or testing reveals a better approach.

Before a major change, explain:
- The current design.
- The proposed design.
- The problem being solved.
- Benefits and trade-offs.
- Affected code and data.
- Migration and testing implications.

Wait for user approval before implementing major architectural changes.
