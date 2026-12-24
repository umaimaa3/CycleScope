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
- **d** is the number of days from S to today (the 0-based cycle-day index). Today comes from the injected `Clock`.
- The **expected date** is S + P.
- The **Ghost extension** is 15 days, a constant in `PredictionEngine`. It is a product rule, not a medical definition.

| State | Rule | Example with P = 28 (1-based actual cycle days) |
|---|---|---|
| `NORMAL` | d ≤ P (the expected date itself is still `NORMAL`) | days 1–29 |
| `EXTENDED` | P < d < P + 15 | days 30–43 |
| `GHOST` | d ≥ P + 15 | day 44 onwards |

The cycle counts as late from the day after the expected date. The backend compares whole dates and has no time-of-day boundary.

The `phase` field always comes from the actual cycle day, so it stays "Luteal" while a cycle is late.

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

### Ghost prompt and late-cycle corrections (Milestone 3)

When the active cycle is in `GHOST`, the frontend shows a prompt asking whether the period is still late or was not logged. Agreed so far:

- A visitor who remembers when the period actually started logs it as a new period start with a past date. This completes the late cycle with its true length; if that length is below the threshold, it is not anomalous.
- The prompt asks for the late cycle's missing period end **before** the new period start, because a period end can only be recorded for the active cycle.
- A visitor who does not remember anything logs their next period when it arrives; the completed cycle is then flagged automatically.
- A "still late" answer will hide projections. It needs a new stored field on the active cycle and is designed in Milestone 3.
- A "not sure about this date" option when logging a period start, which flags the completed cycle as anomalous at the visitor's request, is designed in Milestone 3.
- Calendar events are never affected by prediction state or projections.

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
- **Daily energy tracking.** Energy is recorded as one rating per day. The rating scale is not finalized; 1–5 has been proposed.
- **Visitor control.** Visitors can change energy levels and tasks and regenerate the schedule.
- **Explainable patterns, not ML.** Patterns are found with transparent rule- or statistics-based calculations over the user's own logged energy and symptoms, not machine learning.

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

The current proposal, for review when the milestone begins:

1. Estimate expected energy for each upcoming day from the average logged energy and symptom intensity for the same cycle phase or cycle-day range in past cycles, requiring a minimum number of observations.
2. Use a visitor's logged energy for a day in place of the estimate.
3. Place tasks by deadline and priority, assigning higher-effort tasks to higher-energy days within each day's available time.
4. Explain each placement and report tasks that cannot be scheduled.
5. Treat generated schedules as derived data that is recalculated rather than persisted.

## 7. Feature D — Symptoms and Analytics

Symptoms and analytics support the main features rather than replacing them.

Potential capabilities include:

- Recording symptoms against dates and cycles.
- Summarizing symptom frequency and trends.
- Exploring relationships between self-reported symptoms and cycle phases.
- Using the user's own historical patterns as optional scheduler context.
- Presenting trends without asserting that an association proves causation.

Inspect existing symptom tracking before designing new tables or endpoints.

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

- How the Ghost prompt's "still late" answer is stored, and whether the prompt asks again later.
- How the "not sure about this date" option is recorded when logging a period start.
- What the frontend shows for phase while a cycle is in `GHOST` (actual "Luteal", the projected phase labelled as an estimate, or both).
- Whether visitor-logged period starts that produce implausibly short cycles should be rejected, flagged, or allowed.
- Task data model, scheduling algorithm, and planner UI.
- Energy rating scale.
- Which symptom data should influence scheduling.
- Whether `CalendarEvent` and `Task` should eventually be merged, or whether events should reduce available time.
- Whether visitors can edit the fallback cycle configuration (the current `/setup` page) in the demo.
- Demo session inactivity timeout and per-session data limits.
- Production hosting and deployment configuration, including whether the frontend and backend are served from the same origin.
- Nutrition AI provider and generation strategy (deferred).
- Nutrition knowledge schema (deferred).

Do not silently convert open questions into permanent architecture decisions.
