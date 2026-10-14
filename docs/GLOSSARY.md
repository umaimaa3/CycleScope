# CycleScope Glossary

## Cycle Lifecycle and Data

- **Confirmed Cycle:** A real menstrual cycle recorded from user-confirmed dates. Stored in `CycleHistory`.
- **Active Cycle:** The latest confirmed cycle that has started but has not yet been followed by the start of a new cycle.
- **Completed Cycle:** A confirmed cycle whose successor has started, allowing its actual cycle length to be calculated.
- **Future Prediction:** A dynamically calculated estimate of a future period. It is not stored as a `CycleHistory` record.
- **Ghost Projection:** A hypothetical timeline used when a cycle extends beyond the app's defined threshold. It does not represent a confirmed biological event and is never persisted as actual cycle history.
- **Anomalous Cycle:** A cycle excluded from historical prediction statistics under the app's anomaly-handling rules. It remains part of confirmed history.

## Prediction Behavior

- **NORMAL:** The prediction state before the expected period date.
- **EXTENDED:** The prediction state beginning on the expected period date and continuing until the Ghost threshold.
- **GHOST:** The prediction state after the configured threshold has been crossed.
- **Virtual Pivot:** The projected boundary at the active cycle's start date plus its predicted cycle length. Ghost projections are calculated relative to this boundary.
- **Ripple Effect:** The recalculation of subsequent projected dates when a newly confirmed period start differs from the previous prediction.

## Source of Truth

- **CycleData:** Onboarding or fallback configuration for cycle and period lengths. Confirmed cycle history takes precedence when sufficient eligible data exists.
- **Actual Cycle Length:** The number of days between consecutive confirmed period start dates.
- **Actual Period Length:** The inclusive number of days from a confirmed period start through its confirmed period end.