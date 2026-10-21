# CycleScope — Development Roadmap

## How to Use This Roadmap

- Work on one sub-milestone at a time.
- Mark a task complete only after its behavior has been implemented and appropriately verified.
- Update this roadmap when priorities or design decisions change.
- Record major decisions in `PROJECT_SPEC.md` or `ARCHITECTURE.md` when appropriate.
- Do not implement future milestones prematurely.

## Milestone 0 — Project Handoff and Audit

- [ ] Inspect repository structure and dependencies.
- [ ] Inspect existing backend and frontend functionality.
- [ ] Inspect existing tests and test commands.
- [ ] Verify database schema and configuration.
- [ ] Compare implementation against project documents.
- [ ] Identify discrepancies, obsolete code, and unresolved issues.
- [ ] Establish a known-good Git checkpoint.
  - Blocked until the database-dependent `contextLoads` test has been run and the command-line Java environment is configured correctly (see `TESTING.md` Section 2).
- [ ] Finalize the handoff documents based on the audit.

## Milestone 1 — Finish Historical Statistics

- [ ] Verify `CycleHistory.anomaly` persistence.
  - The `anomaly` column exists as `boolean NOT NULL DEFAULT false` (read-only schema check). Saving `anomaly = true` has not been exercised.
- [ ] Test repository retrieval of completed cycles.
- [x] Test exclusion of anomalous cycles.
  - Tested for cycle length only.
- [x] Test weighted cycle-length averages.
- [ ] Test weighted period-length averages.
- [x] Test fallback with zero, one, and two eligible measurements.
- [x] Test three eligible measurements.
- [x] Test selection of the five most recent eligible measurements.
- [ ] Test independent handling of missing cycle and period lengths.
  - Missing period lengths are tested; missing cycle lengths are not.
- [ ] Verify integration with `PredictionService`.

## Milestone 2 — Complete Prediction State

- [ ] Finalize prediction-state boundary rules.
- [ ] Implement `NORMAL`, `EXTENDED`, and `GHOST`.
- [ ] Keep prediction state separate from `CycleStatus`.
- [ ] Implement the provisional predicted-length-plus-15-day threshold.
- [ ] Define and test exact date boundaries.
- [ ] Mark the current cycle anomalous when Ghost mode is entered.
- [ ] Avoid unnecessary repeated database writes.
- [ ] Verify that entering Ghost mode does not change actual lifecycle state.

## Milestone 3 — Ghost and Ripple Projections

- [ ] Define the projection data model and DTOs.
- [ ] Calculate the virtual pivot from actual start plus predicted length.
- [ ] Generate hypothetical future cycle starts and period dates.
- [ ] Calculate projected cycle days and phases.
- [ ] Keep actual elapsed cycle day separate from projected cycle day.
- [ ] Support multiple future projections.
- [ ] Keep projections out of confirmed cycle history.
- [ ] Verify that a newly recorded actual start supersedes projections.

## Milestone 4 — Cycle Frontend and Calendar

- [ ] Audit current cycle-related UI and API integration.
- [ ] Connect prediction-state data to the frontend.
- [ ] Display actual and projected information distinctly.
- [ ] Display Ghost projections without implying they are confirmed.
- [ ] Integrate predictions into the calendar where appropriate.
- [ ] Handle loading, empty, and error states.
- [ ] Test frontend behavior against backend responses.

## Milestone 5 — Cycle Feature Hardening

- [ ] Test lifecycle transitions.
  - Cycle-start transitions (completing the `ACTIVE` cycle and creating the next one) are covered by service-level unit tests with a mocked repository. Not yet verified against the database.
- [ ] Test early and late actual starts.
- [ ] Test period-end handling.
- [ ] Test historical statistics and anomaly behavior.
- [ ] Validate request data and date handling.
  - Period-start validation is implemented: missing dates, and dates on or before the latest recorded start, are rejected. The rejection is covered by service-level unit tests. The endpoint's HTTP 400 response is not yet tested. Period-end validation and future-dated starts are not yet handled.
- [ ] Verify database persistence across restarts.
- [ ] Remove obsolete code only after confirming it is unused.
- [ ] Review the complete cycle feature for regressions.

## Milestone 6 — Nutrition Insights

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

## Milestone 7 — Symptoms and Analytics

- [ ] Audit existing symptom tracking.
- [ ] Define any missing symptom data structures.
- [ ] Associate recorded symptoms with dates and relevant cycle context.
- [ ] Create historical aggregation logic.
- [ ] Display useful symptom and cycle trends.
- [ ] Handle incomplete data and uncertain phase assignments.
- [ ] Avoid presenting correlations as proof of causation.
- [ ] Test analytics against known sample data.

## Milestone 8 — Task Scheduler

### Requirements and design
- [ ] Audit existing scheduler functionality.
- [ ] Define task fields and validation.
- [ ] Define deadlines, duration, priority, and complexity.
- [ ] Define user availability and schedule horizon.
- [ ] Decide how users provide energy or capacity information.
- [ ] Decide which cycle and symptom signals are useful.
- [ ] Compare simple rule/scoring approaches with alternatives.

### Implementation
- [ ] Implement task creation and editing.
- [ ] Implement schedule generation.
- [ ] Respect availability and deadlines.
- [ ] Handle conflicting or infeasible requirements.
- [ ] Explain or expose useful reasons for task placement.
- [ ] Allow users to review and adjust suggestions.
- [ ] Integrate optional cycle and symptom context.
- [ ] Test schedule boundaries, conflicts, and insufficient availability.

## Milestone 9 — Deployment and Release

- [ ] Review environment configuration.
- [ ] Verify production database setup and migration strategy.
- [ ] Configure backend deployment.
- [ ] Configure frontend production API URL.
- [ ] Configure secure CORS and secrets.
- [ ] Build and deploy frontend and backend.
- [ ] Test production API connectivity.
- [ ] Test persistence and key user flows in production.
- [ ] Update README with setup and deployment instructions.
- [ ] Review privacy and security considerations.
