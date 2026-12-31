# CycleScope Glossary

## Cycle Lifecycle and Data

- **Confirmed Cycle:** A real menstrual cycle recorded from user-confirmed dates. Stored in `CycleHistory`.
- **Active Cycle:** The latest confirmed cycle that has started but has not yet been followed by the start of a new cycle.
- **Completed Cycle:** A confirmed cycle whose successor has started, allowing its actual cycle length to be calculated.
- **Future Prediction:** A dynamically calculated estimate of a future period. It is not stored as a `CycleHistory` record.
- **Ghost Projection:** A hypothetical timeline used when a cycle extends beyond the app's defined threshold. It does not represent a confirmed biological event and is never persisted as actual cycle history.
- **Anomalous Cycle:** A cycle excluded from historical prediction statistics under the app's anomaly-handling rules. A cycle is marked anomalous when it is completed with an actual cycle length of at least the predicted cycle length plus 15 days, the same comparison as the `GHOST` state. It remains part of confirmed history.
- **Uncertain Start Date:** A period start logged with "I am unsure about this date" (`start_date_uncertain`). Measurements that depend on it get half weight in historical statistics. It does not make a cycle anomalous.
- **Undo Period Start:** Deleting the active cycle and reopening the previous cycle as `ACTIVE`, used to correct a wrongly logged period start.

## Prediction Behavior

- **Prediction State:** The derived status of the active cycle relative to its expected period date: `NORMAL`, `EXTENDED`, or `GHOST`. It is calculated on each request, never stored, and separate from `CycleStatus`. Exact rules are in `PROJECT_SPEC.md` Section 4.
- **Expected Period Date:** The active cycle's start date plus its predicted cycle length.
- **Ghost Threshold:** The expected period date plus 15 days; the first date in the `GHOST` state.
- **NORMAL:** The prediction state up to and including the expected period date.
- **EXTENDED:** The prediction state from the day after the expected period date until the day before the Ghost threshold.
- **GHOST:** The prediction state from the Ghost threshold onwards.
- **Virtual Pivot:** The expected period date, used as the start of the hypothetical timeline in the `GHOST` state. Ghost projections are calculated relative to this boundary.
- **Projected Cycle:** A hypothetical future cycle returned with a prediction, with a projected start date and projected period dates. Never stored.
- **Ripple Effect:** The recalculation of subsequent projected dates when a newly confirmed period start differs from the previous prediction.
- **Extended Cycle:** An active cycle in the `EXTENDED` state: the period is late, but the Ghost threshold has not been reached.
- **Ghost Cycle:** An active cycle in the `GHOST` state, for which Ghost projections are shown.
- **Actual Cycle Day:** The 1-based number of days since the active cycle's confirmed start. It keeps increasing when a cycle is late and never wraps.
- **Days Late:** The number of days from the expected period date to today, 0 when the period is not late.
- **Late Day:** A day of the active cycle after its expected period date.
- **Still-Late Answer:** A visitor's answer to the Ghost prompt that the period has not started (`late_confirmed_on`). It hides projections for one predicted cycle length, after which the prompt is shown again.
- **Ghost Prompt:** The Dashboard prompt shown in the `GHOST` state, asking whether the period has started or is still late.
- **Projected Day:** A calendar date whose phase or period information is an estimate rather than confirmed.
- **Projected Cycle Day:** The 1-based cycle day within the projected cycle that contains today, on the hypothetical timeline calculated from the virtual pivot. It restarts at 1 with each projected cycle. Only calculated in the `GHOST` state, and kept separate from the actual cycle day.

## Demo

- **Demo Session:** A visitor's temporary, isolated use of the demo, identified by a random identifier stored in the browser's `sessionStorage`. It is not an account and does not authenticate anyone.
- **Workspace:** The set of records owned by one demo session. Every visitor-modifiable record belongs to exactly one workspace.
- **Scenario:** A named fictional starting dataset, such as the default regular cycle or the Extended and Ghost test scenarios.
- **Scenario Template:** The read-only stored form of a scenario. Its dates are day offsets relative to the session creation date.
- **Reset:** Replacing a session's workspace data with a fresh copy of its scenario template.

## Planning

- **Calendar Event:** A dated note or commitment on the calendar (`CalendarEvent`). Not a planner task.
- **Task:** A schedulable item for the task planner. Separate from `CalendarEvent`. Not yet implemented.
- **Energy Log:** A user's single energy rating for one day, from 1 (very low) to 5 (very high).
- **Energy Stretch:** Consecutive cycle days on which a person's energy is usually higher or lower than their own average.
- **Usual Days:** Consecutive cycle days on which a person often logs the same symptom.

## Source of Truth

- **CycleData:** Onboarding or fallback configuration for cycle and period lengths. Confirmed cycle history takes precedence when sufficient eligible data exists.
- **Actual Cycle Length:** The number of days between consecutive confirmed period start dates.
- **Actual Period Length:** The inclusive number of days from a confirmed period start through its confirmed period end.