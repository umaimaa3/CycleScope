# CycleScope — Project Specification

## 1. Product Vision

CycleScope is a full-stack application that combines menstrual cycle tracking, contextual nutrition insights, and task scheduling.

The goal is to help users understand their recorded cycle patterns, explore relevant nutrition information, and plan their time using their own preferences and experiences.

The product should prioritize transparency, user control, maintainable architecture, and useful functionality over unnecessary complexity.

### Product direction: public portfolio demo

CycleScope is being developed as an **interactive public portfolio demo**, not as a production application for real users. In this document, "user" means a demo visitor exploring a fictional person's data.

- Visitors use the demo without accounts, registration, or login.
- The demo starts from entirely fictional data.
- Visitors can experiment freely; their changes are temporary, isolated from other visitors, and resettable.
- The demo is demo-first: there is no separate personal or single-user mode.

See Section 3 for the demo requirements and `ARCHITECTURE.md` Section 4 for the intended mechanism.

## 2. Technology Stack

- Frontend: React, Vite, JavaScript, React Router
- Backend: Spring Boot, Java 21
- Persistence: Spring Data JPA / Hibernate
- Database: PostgreSQL

Verify the exact current dependencies, versions, project structure, and configuration in the repository.

## 3. Public Demo Requirements

### Confirmed decisions

- **No authentication.** No user accounts, registration, login, or production multi-user infrastructure.
- **Fictional starting data.** A fixed fictional starting dataset is stored in PostgreSQL as read-only template data. Visitors never modify it.
- **Isolated, temporary visitor changes.** Each visitor works in their own demo session. Changes in one session are never visible to another session and never alter the template data.
- **Session storage.** The frontend keeps the demo session identifier in `sessionStorage`, so each browser tab has its own session and closing the tab abandons it. Abandoned sessions are deleted by the backend after a period of inactivity.
- **Reset.** Visitors can reset their session to the original fictional starting state.
- **Session expiry.** A session stops working after 24 hours without activity and is then deleted with its data (decided on 2026-12-29).
- **Cycle setup.** Visitors can edit the cycle setup page; reset undoes it (decided on 2026-12-29).
- **Coherent over time.** Date-dependent information (cycle dates, cycle day, phase, predictions, and daily planning) stays consistent with the current date. Starting data is defined relative to the date a session is created, not as fixed calendar dates, so it never needs to be manually updated.
- **Default scenario.** The main demo uses a fictional person with a relatively regular cycle so visitors can easily explore the main features.
- **Edge-case scenarios.** Separate fictional scenarios for Extended and Ghost cycles are used for automated tests and for screenshots in portfolio and project documentation. They are not part of the main demo experience for now.
- **Features to showcase:** cycle tracking, the calendar, predictions, period logging, symptom logging, daily energy logging, and the task planner, where visitors can change energy levels and tasks and regenerate their schedule.
- **Backend calculations.** Visitor changes are processed by the existing Spring Boot backend and Java calculation logic. Calculations are not moved into the browser.

### Responsible demo behavior

- Show visitors that all data is fictional and that the demo is not medical advice.
- Ask visitors not to enter real health information. Because free-text fields cannot prevent it, delete session data when sessions expire and avoid logging request contents.
- Limit how much data a single session can create.

## 4. Feature A — Cycle Tracking and Prediction

### Goals

- Record actual period starts and ends.
- Maintain confirmed historical cycle records.
- Calculate current cycle day and phase.
- Estimate future period dates and durations.
- Use eligible historical data to improve predictions.
- Represent late cycles without fabricating confirmed events.
- Display confirmed data and projections distinctly.

### Confirmed data model

`CycleHistory` represents an actual cycle, not a prediction.

The intended lifecycle is:

- `ACTIVE`: an actual cycle has started and has not yet been superseded by a subsequent actual period start.
- `COMPLETED`: a subsequent actual period start has established the end of the previous cycle.

Period end is a separate event and does not, by itself, complete the cycle.

When a new actual period start is recorded, the previous active cycle is completed, its actual cycle length is calculated, and a new active cycle is created.

### Historical statistics

- Use completed, non-anomalous cycles.
- Use the five most recent eligible cycles.
- Weight more recent observations more heavily.
- Give half weight to measurements that depend on an uncertain start date (see "Uncertain start dates" below).
- Require at least three eligible measurements before replacing configured fallback values.
- Calculate cycle-length and period-length averages independently.

The `CycleData` configuration provides fallback values when there is insufficient history.

### Prediction states and Ghost projections

Extended Cycle and Ghost Cycle handling remain core prediction features of the underlying application, even though the main demo uses a regular-cycle scenario. Without them, a late cycle shows a predicted date in the past and an indefinitely continuing phase, and future-dated features such as the calendar and task planner have no reliable projected cycle day.

The states are `NORMAL`, `EXTENDED`, and `GHOST`. Ghost projections are hypothetical: entering Ghost mode must not create fake confirmed cycles or change the actual cycle's confirmed start date.

### Prediction-state rules (decided)

Decided on 2026-12-23. In these rules:

- **S** is the reference start date: the active cycle's confirmed start, or `CycleData.lastPeriod` when no cycle history exists. The same rules apply in both cases.
- **P** is the predicted cycle length from `HistoricalStatisticsService`.
- **d** is the number of days from S to today (the 0-based cycle-day index). Today is the visitor's local date (`VisitorClock`).
- The **expected date** is S + P.
- The **Ghost extension** is 15 days, a constant in `PredictionEngine`. It is a product rule, not a medical definition.

| State | Rule | Example with P = 28 (1-based actual cycle days) |
|---|---|---|
| `NORMAL` | d ≤ P (the expected date itself is still `NORMAL`) | days 1–29 |
| `EXTENDED` | P < d < P + 15 | days 30–43 |
| `GHOST` | d ≥ P + 15 | day 44 onwards |

The cycle counts as late from the day after the expected date. The backend compares whole dates and has no time-of-day boundary.

The `phase` field always comes from the actual cycle day, so it stays "Luteal" while a cycle is late.

Decided on 2026-12-25: a confirmed cycle's phases use its logged period length once a period end has been logged, and the predicted period length before that (`PredictionEngine.periodLengthForPhase`). The prediction and the calendar use the same rule. Projected cycles always use the predicted period length. Logging a period end does not change the predicted period length, because only completed cycles are used in historical statistics.

### Projections (decided)

Every prediction returns 3 projected future cycles, each with a projected start date and projected period dates.

- **`NORMAL`:** the first projected cycle starts on the expected date (S + P). Each later one starts P days after the previous one.
- **`EXTENDED`:** the first projected start is the later of the expected date and today, so it moves forward one day at a time while the period is late. Later projected cycles move with it.
- **`GHOST`:** projections are calculated from the **virtual pivot**, S + P. Projected cycles start on the pivot and every P days after it. The response includes the projected cycle that contains today, followed by the 3 future projected cycles. Earlier projected cycles are left out. The projected cycle day and projected phase come from the projected cycle that contains today, and the projected cycle day restarts at 1 with each projected cycle.

On the first Ghost day, the projection moves from "period expected today" to the pivot timeline, which assumes the period started around the expected date and was not logged. This jump is intentional.

The actual cycle day keeps increasing and is never replaced by the projected cycle day. When a new actual period start is recorded, predictions are recalculated from that confirmed event and the previous Ghost timeline is disregarded.

### Prediction API (decided)

`CyclePredictionDTO` is extended additively, and existing fields keep their meaning (`predictedStartDate` stays S + P, even when that date has passed). New fields:

- `predictionState`: `NORMAL`, `EXTENDED`, or `GHOST`.
- `expectedStartDate`: S + P.
- `ghostThresholdDate`: S + P + 15, the first `GHOST` date.
- `projectedCycleDay` and `projectedPhase`: filled only in `GHOST`, null otherwise.
- `projections`: the projected cycles described above.

### Anomaly marking (decided)

A cycle is marked anomalous **when it is completed**, not when Ghost mode is entered. When a new actual period start completes the active cycle, the completed cycle is flagged as anomalous if its actual cycle length is at least P + 15. This is the same comparison as the `GHOST` state: a cycle that reached `GHOST` on any day before completion is anomalous.

- P is calculated in `recordPeriodStart` immediately before the active cycle is completed, so it is the same P that the prediction used the day before.
- The prediction state of the active cycle is derived on every request and is not stored.
- Prediction requests must not write to the database.
- This gives the same historical statistics as marking on Ghost entry, because only completed cycles are used for statistics.
- The unused `CycleHistoryService.markCurrentCycleAsAnomaly()` is removed.

### Ghost prompt and late-cycle corrections (decided)

Decided on 2026-12-25 for Milestone 3. When the active cycle is in `GHOST`, the Dashboard shows a prompt asking whether the period has started or is still late.

- A visitor who remembers when the period actually started logs it as a new period start with a past date. This completes the late cycle with its true length; if that length is below the threshold, it is not anomalous.
- The prompt asks for the late cycle's missing period end **before** the new period start, because a period end can only be recorded for the active cycle.
- A visitor who does not remember anything logs their next period when it arrives; the completed cycle is then flagged automatically.
- Calendar events are never affected by prediction state or projections.

### "Still late" answer (decided)

- The answer is stored as a nullable date on the active cycle (`late_confirmed_on`, added by a new migration), set to today when the visitor answers. It belongs to that cycle and has no effect once the cycle is completed.
- While the answer is in effect, the state stays `GHOST`, but no projections, projected cycle day, or projected phase are returned. The Dashboard says the period is late and that no estimate is shown, and the calendar shows no projected days.
- The answer is in effect for P days after it was given. From `late_confirmed_on` + P onwards, the prompt is shown again and projections return until the visitor answers again.
- The visitor can log a period start or end at any time, whether or not the answer is in effect.
- The backend decides whether the prompt is due and whether projections are hidden, and returns both in the prediction response.

### Uncertain start dates (decided)

- Whenever a period start is logged, the visitor can tick "I am unsure about this date". It is stored as `start_date_uncertain` on the new cycle.
- An uncertain start date affects two measurements: the length of the cycle it completes, and the new cycle's own cycle and period lengths.
- In historical statistics, a cycle length gets half weight if the cycle's own start or the next cycle's start is uncertain. A period length gets half weight if the cycle's own start is uncertain.
- The half weight multiplies the existing recency weight. A half-weight measurement still counts towards the three-measurement minimum.
- The anomaly rule takes priority: a cycle reaching P + 15 is excluded whether or not its start is uncertain. An uncertain start does not by itself make a cycle anomalous.

### Period start rules (decided)

Decided on 2026-12-26, after a browser test showed that days of the same period could be logged as new period starts:

- A new period start cannot fall inside the active cycle's current period: from its start through the logged end, or through the start plus the predicted period length minus one day when no end is logged. Those dates can only be logged as the period end.
- A new period start must be at least 15 days after the active cycle's start (`PredictionEngine.MINIMUM_CYCLE_LENGTH`), matching the setup page's minimum cycle length.
- A period can last at most 15 days (`PredictionEngine.MAXIMUM_PERIOD_LENGTH`), the setup page's maximum. Once a period end is logged, the calendar no longer offers to log one; the visitor clears it first to change it (decided on 2026-12-30).
- The days between a logged start and a logged end are logged period days; there is no separate logging of individual days.
- The prediction response returns `earliestNextStartDate`, calculated by the same function the backend uses to validate a start, so the calendar and the Ghost prompt follow the same rule. It is null when no cycle has been logged. The calendar offers "Log period start" only from that date and shows no hint on earlier dates (decided on 2026-12-26).

### Correcting logged dates (decided)

- **Undo the latest period start.** Deletes the active cycle and reopens the previous cycle: its status returns to `ACTIVE`, and its actual cycle length and anomaly flag are cleared. Its own period end, uncertainty flag, and "still late" answer are kept. If there is no previous cycle, the prediction falls back to `CycleData.lastPeriod`. Only the active cycle can be undone (409 otherwise). The UI asks for confirmation first.
- **Clear the period end.** Removes the active cycle's period end and period length. Only the active cycle (409 otherwise).
- Older cycles cannot be edited; larger corrections use the demo reset (Milestone 5).

### Phase display while in `GHOST` (decided)

- The Dashboard's main phase is the projected phase, labelled as an estimate, with the projected cycle day. Below it, the actual cycle day and the number of days late are shown, so the confirmed data stays visible.
- Nutrition uses the projected phase in `GHOST`, labelled as an estimate.
- While a "still late" answer is in effect, there is no projected phase, so the Dashboard and Nutrition show the actual phase with the late notice.
- Outside `GHOST`, the actual phase is shown. In `EXTENDED`, the Dashboard also shows the number of days late.
- The Dashboard shows one line about the period, from logged data only: "Next period expected" in `NORMAL`, and "Period expected [date] · [n] days late" in `EXTENDED` and `GHOST`. Estimated dates are not shown there; estimates appear only where they are labelled as estimates (the phase block and the calendar's projected days). Decided on 2026-12-26.

### Prediction API additions (Milestone 3)

Added to `CyclePredictionDTO`, alongside the Milestone 2 fields:

- `cycleStartDate`: S, so the Dashboard shows the confirmed start instead of `CycleData.lastPeriod`.
- `daysLate`: the number of days after the expected date, 0 when not late.
- `ovulationDay`: from `PredictionEngine`, so `PhaseTimeline` does not repeat the calculation.
- `phasePeriodLength`: the period length used for the actual cycle's phase (the logged length once a period end is logged), so `PhaseTimeline` matches the phase.
- `ghostPromptDue` and `projectionsHidden`: from the "still late" rules above.

### Calendar (decided)

The calendar gets per-day information from `GET /api/calendar-days?from=…&to=…` instead of calculating it in the browser. Requests are limited to 42 days, enough for one month grid. For each date it returns the phase, whether the date is a period day, whether each of those is confirmed or projected, and whether the date is a late day.

| Date | What it shows |
|---|---|
| In a completed cycle | Confirmed. Phases use that cycle's actual cycle length and actual period length (or the predicted period length if no end was logged). Period days are the logged start through the logged end, or only the start day if no end was logged. |
| In the active cycle, up to today | Confirmed phase from the actual cycle day. Days after the expected date are late days. If no period end is logged, period days after the start are projected, using the predicted period length. In `GHOST`, days from the start of the projected cycle containing today are projected instead (still marked late), so the calendar matches the projected cycle day on the Dashboard. |
| After today | Projected, from the projections above and the remaining days of the active cycle. Nothing is projected while a "still late" answer is in effect. |
| Before the first logged cycle | Nothing. |

- Past and future phases use the same colours, because every phase is calculated; only days outside the shown month are faded. Logged period days have a solid outline and projected ones a dashed outline, explained in the legend. Decided on 2026-12-29, replacing lighter colours for projected days.
- Visitors can move between months, from the month of the first logged cycle (or `CycleData.lastPeriod` with no history) to the month of the last projected period end.
- Tapping a date opens a panel with "Log period start", "Log period end", and the existing "Add a task" (which creates a calendar event). Period actions are offered only for today and past dates. A start must be after the latest cycle's start; an end must be on or after the active cycle's start. The backend enforces the same rules.
- The Dashboard's "Log period" button opens the calendar with today selected.

## 5. Feature B — Nutrition Insights

### Current functionality

Nutrition insights are currently hardcoded by cycle phase. Nutrient recommendations are also hardcoded.

Inspect the existing frontend, backend, data structures, and user flows before replacing anything.

The demo uses the existing hardcoded nutrition content. AI-generated nutrition insights are deferred and not scheduled in the current roadmap.

### Intended direction

Build contextual nutrition insights that may consider:

- Current or projected cycle phase.
- User-reported cravings.
- Meal type, such as breakfast, lunch, dinner, or snack.
- Food preferences and dietary restrictions, if collected.
- A curated set of relevant nutrients and food sources.
- Optional user-provided context that is genuinely useful.

The system should produce practical, understandable meal ideas and general educational information.

### Proposed approach

1. Preserve and document the existing experience.
2. Define a structured, curated nutrition knowledge source.
3. Define the inputs the user can provide.
4. Build a backend component that assembles the relevant context.
5. Evaluate an external AI model for generating natural-language insights.
6. Validate the output structure and handle failures safely.
7. Integrate the generated insights into the existing UI.
8. Test output quality, fallback behavior, and privacy.

The AI should use curated information as grounding context rather than inventing nutrient facts. Generated content must not diagnose conditions, prescribe treatment, or imply that every person experiences the same phase-related effects.

The choice of provider, prompt design, data model, caching, and generation frequency remains open until the existing implementation is inspected.

## 6. Feature C — Task Planner

The task planner is on the roadmap but is **not implemented**. Its detailed data model, scheduling algorithm, and UI are not finalized. The Calendar page's existing "Add a task" input creates a `CalendarEvent` (a date and text), not a planner task.

### Goal

Help users plan tasks across a week or month using practical constraints, their logged energy levels, and patterns found in their own logged history.

### Confirmed decisions

- **`CalendarEvent` and `Task` are separate concepts for now.** A `CalendarEvent` is a dated note or commitment; a `Task` is a schedulable item for the planner. Whether they should later be merged, or whether events should reduce a day's available capacity, is undecided.
- **Daily energy tracking.** Energy is recorded as one rating per day, from 1 to 5 (Section 7).
- **Visitor control.** Visitors can change energy levels and tasks and regenerate the schedule.
- **Explainable patterns, not ML.** Patterns are found with transparent rule- or statistics-based calculations over the user's own logged energy and symptoms, not machine learning.

### Signals for expected energy (decided)

Decided on 2026-12-29. In order of priority:

1. The daily energy rating, the most direct signal.
2. Logged symptoms, both negative and positive, which refine and explain it. Positive options are Focused, Motivated, Good mood, Calm, and Sociable. "High energy" is left out because the rating covers it. Positive logging also separates a good day from a day with nothing logged.
3. General phase information, only as a fallback when there is not enough history for that part of the cycle, and always labelled as general. It affects a schedule only slightly.

### Potential inputs

- Task name and description.
- Estimated duration.
- Complexity or effort.
- Priority.
- Deadline.
- Available time.
- User-reported daily energy.
- Cycle phase, projected cycle day, and prediction uncertainty.
- User-reported symptoms and relevant historical patterns.
- Existing commitments.

Only collect and use inputs that are justified by the feature requirements.

### Desired behavior

- Generate a proposed schedule.
- Respect deadlines and available time.
- Make task placement understandable.
- Handle conflicting requirements.
- Let users review and adjust suggestions.
- Avoid presenting cycle phase as a guaranteed measure of an individual's energy or ability.
- Describe patterns as what this person's logged history shows, not as general facts about cycles.

### Algorithm

The implementation is undecided. Begin by defining requirements and constraints. A rule-based or scoring-based approach may be sufficient. Consider optimization or constraint-satisfaction techniques only if the requirements justify them.

Ideas to review when the milestone begins: a task type (focus, physical, social, or admin) that can be matched to logged symptoms; showing how much history an estimate is based on; and planning less on days with low expected energy.

The current proposal, for review when the milestone begins:

Use the estimate for each cycle day (Section 7), not phases, when looking for patterns. Symptoms and energy often change within a phase: for example, days 1 and 2 of a period can be much harder than its last days, and one average for the whole phase would be wrong for both. The demo scenario's symptoms follow this pattern as this fictional person's history, not as a general rule. Decided on 2026-12-29.

1. Estimate expected energy for each upcoming day from the energy estimate for its cycle day (Section 7), falling back to general phase information.
2. Use a visitor's logged energy for a day in place of the estimate.
3. Place tasks by deadline and priority, assigning higher-effort tasks to higher-energy days within each day's available time.
4. Explain each placement and report tasks that cannot be scheduled.
5. Treat generated schedules as derived data that is recalculated rather than persisted.

## 7. Feature D — Symptoms, Energy, and Patterns

Symptoms, energy, and patterns support the main features rather than replacing them.

### Logging (decided)

Decided on 2026-12-30:

- **Energy:** one rating per day from 1 to 5 (Very low, Low, Medium, High, Very high). Saving again for the same date replaces the rating.
- **Symptoms:** the existing nine options, plus the positive options Focused, Motivated, Good mood, Calm, and Sociable. Each has an intensity from 1 to 5. The backend knows which options are positive and accepts only listed options, so visitors cannot enter free text here.
- Both can be logged for today on the Dashboard, and for today or a past date in the calendar's day panel. Future dates are rejected.

### Finding patterns (decided)

Decided on 2026-12-30. Cycle days are not put into fixed groups, because people differ; the app finds each person's own stretches. All calculations are in the backend, in a pure class like `PredictionEngine`.

1. **Cycles used:** the active cycle and the 6 most recent completed, non-anomalous cycles.
2. **Lining up cycles of different lengths:** days up to ovulation are counted from the cycle's start, and later days are counted back from the next period. Days with no equivalent in the predicted cycle length are left out. The active cycle is assumed to have the predicted length. While its period is late, only its days up to ovulation are used, because the next period to count back from is unknown.
3. **Estimate per cycle day:** the weighted average of the entries for that day (weight 1) and the days before and after it (weight ½). A day needs entries from at least 3 cycles.
4. **Comparison:** each day's estimate is compared with the person's own average, which is the average of the daily estimates.
5. **Stretch:** at least 2 consecutive days on the same side of the average, where each differs by at least 0.5 and by at least 2.5 times its standard error, and at least two thirds of the cycles with entries in the stretch agree. The stretch then extends over neighbouring days on the same side that differ by at least 0.5, so one borderline day does not split it.
6. **Symptoms:** a symptom's usual days are at least 2 consecutive cycle days on which it was logged in at least 3 cycles and in at least half of the cycles that have any entry (energy or a symptom) on that day. A day with nothing logged is unknown, not symptom-free.

The standard-error condition was added after a simulation (6 cycles, 85% of days logged, 400 made-up people). Without it, a pattern was reported for 18% of people who had none, and for 56% with only 3 cycles. With it, this fell to 2% and 4%. Clear patterns were still found for 86–99% of people with 6 cycles, but only for 45–64% with 3, so a missing pattern early on does not mean that there is none. For symptoms, a similar simulation gave false patterns for 0–1% of people. With 6 cycles, it found strong patterns for 89% of people and milder ones for 53–68%; with 3 cycles, at most 15%. Allowing single days, or counting neighbouring days, gave far more false patterns.

The finished code was measured in the same way with 300 made-up people: energy patterns were falsely reported for 3% (6 cycles) and 4% (3 cycles) of people, and clear low days were found for 87–100% with 6 cycles and 47–76% with 3. `PatternEngineTest` repeats the 6-cycle checks and the false-pattern checks.

### What is shown (decided)

| Situation | Shown |
|---|---|
| A pattern was found | The person's own pattern and the number of cycles it is based on |
| No pattern, and either fewer than 6 completed cycles or estimates for under 80% of cycle days | General phase information, labelled as general, and a short invitation to keep logging |
| No pattern with 6 completed cycles and estimates for at least 80% of cycle days | "Your energy looks fairly steady across your cycle." General information is not shown, because it would contradict their own data |

- **Dashboard:** the energy curve above the Cycle Progress bar, on the same scale and with the same marker for today. When there is a pattern, a sentence about it replaces "How you might feel today".
- **Insights page:** a larger energy chart with individual entries, each symptom's usual days, and the number of cycles behind each pattern. It uses the same backend result as the Dashboard.
- Patterns are described as what this person's history shows, never as proof of a cause.

## 8. Privacy and Responsible Behavior

- Collect only information needed for the features.
- Protect sensitive cycle and symptom information, even though demo data is intended to be fictional.
- Keep provider API keys on the backend, never in frontend code.
- Avoid sending identifiable or unnecessary personal data to external AI services.
- Clearly distinguish recorded facts from generated suggestions and predictions.
- Give users control over their tasks and recorded data.

## 9. Out of Scope for the Current Plan

- ML-based cycle prediction and model training.
- User accounts, registration, login, and authentication.
- Production multi-user infrastructure and use by real users with real health data.
- AI-generated nutrition insights (deferred; see Section 5).

Prioritize completing, testing, and deploying the public demo and its cycle-tracking, symptom, and task-planning features before considering additional major capabilities.

## 10. Open Decisions

Maintain an explicit list of unresolved questions, including:

- Task data model, scheduling algorithm, and planner UI.
- Which symptom data should influence scheduling.
- Whether `CalendarEvent` and `Task` should eventually be merged, or whether events should reduce available time.
- Per-session data limits.
- Production hosting and deployment configuration, including whether the frontend and backend are served from the same origin.
- Nutrition AI provider and generation strategy (deferred).
- Nutrition knowledge schema (deferred).

Do not silently convert open questions into permanent architecture decisions.
