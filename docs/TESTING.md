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

- [ ] Identify the backend test framework and run command.
- [ ] Identify the frontend test framework and run command.
- [ ] Run existing tests.
- [ ] Run relevant builds.
- [ ] Record pre-existing failures separately from new failures.
- [ ] Identify which behaviors currently lack automated coverage.

Use the commands and dependencies actually present in the repository.

## 3. Cycle Lifecycle

### Starting a cycle

- [ ] Recording the first actual start creates cycle 1 with `ACTIVE` status.
- [ ] A second actual start completes the previous cycle.
- [ ] The previous cycle's actual length is calculated correctly.
- [ ] The new cycle receives the next cycle number.
- [ ] The new cycle is `ACTIVE`.
- [ ] Invalid or missing dates are handled appropriately.

### Ending a period

- [ ] Actual end date is recorded.
- [ ] Actual period length includes both start and end dates.
- [ ] Ending a period does not complete the cycle.
- [ ] Cycle length remains unset until the next actual start establishes it.

### Early and late starts

- [ ] An early actual start overrides the existing projection.
- [ ] A late cycle remains `ACTIVE` after the expected date.
- [ ] Actual cycle day continues increasing without wrapping.
- [ ] Recording a new actual start completes the previous cycle and creates the new one.

## 4. Historical Statistics

### Cycle-length prediction

- [ ] Zero eligible measurements uses the configured fallback.
- [ ] One eligible measurement uses the fallback.
- [ ] Two eligible measurements use the fallback.
- [ ] Three eligible measurements use a weighted average.
- [ ] The five most recent eligible measurements are selected.
- [ ] Older cycles receive lower weights.
- [ ] Newer cycles receive higher weights.
- [ ] Anomalous cycles are excluded.
- [ ] Records without an actual cycle length are excluded from this calculation.

### Period-length prediction

- [ ] The same minimum-history rule applies independently.
- [ ] Period lengths are weighted correctly.
- [ ] Missing period lengths do not invalidate otherwise usable cycle-length data.
- [ ] Anomalous cycles are excluded.
- [ ] Rounding is consistent and tested.

## 5. Prediction States and Ghost Mode

### State boundaries

- [ ] Before the expected date, state is `NORMAL`.
- [ ] At the expected date, state follows the documented boundary rule.
- [ ] Within the extension window, state is `EXTENDED`.
- [ ] At and beyond the Ghost threshold, state follows the documented boundary rule.
- [ ] The threshold uses the predicted cycle length and configured extension.
- [ ] Boundary dates are tested explicitly.

### Ghost behavior

- [ ] Entering Ghost mode flags the relevant actual cycle as anomalous.
- [ ] Repeated prediction requests do not cause unnecessary writes.
- [ ] The actual cycle remains `ACTIVE`.
- [ ] No fabricated confirmed cycle is inserted.
- [ ] Virtual pivot uses actual start plus predicted cycle length.
- [ ] Projected cycle day and actual elapsed cycle day remain separate.
- [ ] Projected phases are consistent with the documented calculation.
- [ ] Multiple future projections have consistent dates.
- [ ] A newly recorded actual start supersedes Ghost projections.

## 6. API and Frontend

- [ ] Successful requests return the expected response structure.
- [ ] Invalid requests are handled consistently.
- [ ] Empty or missing data is handled gracefully.
- [ ] Loading and error states are usable.
- [ ] The frontend displays confirmed data and projections distinctly.
- [ ] Cycle calculations are not duplicated in frontend components.
- [ ] Existing API consumers continue to work after changes.

## 7. Nutrition Insights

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

## 8. Symptoms and Analytics

- [ ] Symptoms are associated with the correct recorded dates.
- [ ] Incomplete history is handled.
- [ ] Aggregations match known sample data.
- [ ] Missing data does not produce misleading results.
- [ ] Trends are described as associations rather than proven causes.
- [ ] Only relevant user-authorized data is used.

## 9. Scheduler

- [ ] Tasks can be created, edited, and validated.
- [ ] Generated tasks fit within available time.
- [ ] Deadlines and priority are handled consistently.
- [ ] Conflicting requirements are detected.
- [ ] Infeasible schedules produce a useful explanation or fallback.
- [ ] The scheduler handles incomplete task data.
- [ ] User-reported energy and preferences are respected.
- [ ] Cycle phase is treated as contextual, not as a guaranteed energy level.
- [ ] Optional symptom context does not break scheduling.
- [ ] Users can review and adjust the proposed schedule.

## 10. Persistence and Regression

- [ ] Important records persist after application restart.
- [ ] Schema changes work with the configured database.
- [ ] Existing records remain valid after migrations.
- [ ] No future projections are stored as confirmed history.
- [ ] Existing cycle behavior still works after nutrition or scheduler changes.
- [ ] Frontend and backend builds succeed.
- [ ] No secrets or unintended files appear in the final diff.

## 11. Milestone Completion Record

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