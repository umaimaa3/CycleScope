# CycleScope — Architecture

## 1. Current Technology

- React + Vite + JavaScript frontend.
- Spring Boot + Java backend.
- Spring Data JPA / Hibernate persistence.
- PostgreSQL database.

Claude must inspect the actual repository to verify the current package structure, controllers, services, entities, repositories, routes, API contracts, and configuration.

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

It should remain independent of database access and application state.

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

A prediction DTO may expose both actual information and hypothetical projections, but it must distinguish them clearly.

## 4. Database and Entity Changes

Before modifying entities or schema:

1. Inspect the entity and existing database schema.
2. Check the Hibernate schema-generation configuration.
3. Determine whether a migration is needed.
4. Consider existing user data and backward compatibility.
5. Test the change against a development database.

Never assume that editing a Java entity automatically updates every existing database. Never truncate or delete user data to work around a schema issue.

## 5. Frontend Responsibilities

The frontend should:
- Collect user input.
- Call backend APIs.
- Display confirmed history and predictions distinctly.
- Render nutrition insights and schedules.
- Handle loading, empty, and error states.

The frontend should not independently recalculate cycle day, phase, Ghost thresholds, or historical averages when those are backend responsibilities.

Inspect existing components and API calls before changing the frontend.

## 6. Nutrition Architecture Direction

The potential future flow is:

`User inputs + cycle context → Context builder → Curated nutrition data → AI generation → Output validation → UI`

This is a proposed direction, not an implemented architecture.

Keep provider-specific calls behind a backend boundary so that the provider can be changed without rewriting the frontend or core cycle logic.

## 7. Scheduler Architecture Direction

The potential future flow is:

`Tasks + availability + user preferences + optional cycle/symptom context → Scheduling logic → Proposed schedule → UI`

Keep the scheduling algorithm replaceable. Avoid tying the task data model to a specific algorithm before requirements are established.

## 8. API Contracts

Before changing an API:
- Locate its controller, DTOs, service, and frontend caller.
- Identify existing consumers.
- Preserve compatibility when practical.
- Update related tests and frontend usage together.
- Document any intentional breaking change.

## 9. Dependency and Security Rules

- Do not add libraries without a clear reason.
- Do not place secrets in source code or frontend environment variables exposed to the browser.
- Keep external AI credentials on the backend.
- Avoid sending unnecessary user data to external services.
- Do not log sensitive cycle or symptom information unnecessarily.

## 10. Architecture Changes

The architecture may evolve when implementation or testing reveals a better approach.

Before a major change, explain:
- The current design.
- The proposed design.
- The problem being solved.
- Benefits and trade-offs.
- Affected code and data.
- Migration and testing implications.

Wait for user approval before implementing major architectural changes.