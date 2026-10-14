# CycleScope — Project Specification

## 1. Product Vision

CycleScope is a full-stack application that combines menstrual cycle tracking, contextual nutrition insights, and task scheduling.

The goal is to help users understand their recorded cycle patterns, explore relevant nutrition information, and plan their time using their own preferences and experiences.

The product should prioritize transparency, user control, maintainable architecture, and useful functionality over unnecessary complexity.

## 2. Technology Stack

- Frontend: React, Vite, JavaScript, React Router
- Backend: Spring Boot, Java 21
- Persistence: Spring Data JPA / Hibernate
- Database: PostgreSQL

Verify the exact current dependencies, versions, project structure, and configuration in the repository.

## 3. Feature A — Cycle Tracking and Prediction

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

The intended states are `NORMAL`, `EXTENDED`, and `GHOST`.

- `NORMAL`: the expected period start date has not passed.
- `EXTENDED`: the expected date has passed, but the Ghost threshold has not been crossed.
- `GHOST`: the cycle has crossed the configured prediction threshold.

The current proposed threshold is the predicted cycle length plus 15 days. Treat this as a provisional product rule, not a medical definition.

Ghost projections are hypothetical. Entering Ghost mode must not create fake confirmed cycles or change the actual cycle's confirmed start date.

The proposed virtual pivot is:

`actual cycle start date + predicted cycle length`

Keep the actual elapsed cycle day separate from the projected Ghost cycle day. Projected phases should be available for future features.

When a new actual period start is recorded, recalculate predictions from that confirmed event and disregard the previous Ghost timeline.

Exact boundary semantics and the final API representation must be verified and tested before implementation.

## 4. Feature B — Nutrition Insights

### Current functionality

Nutrition insights are currently hardcoded by cycle phase. Nutrient recommendations are also hardcoded.

Inspect the existing frontend, backend, data structures, and user flows before replacing anything.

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

## 5. Feature C — Task Scheduler

### Goal

Help users plan tasks across a week or month using practical constraints and personal context.

### Potential inputs

- Task name and description.
- Estimated duration.
- Complexity or effort.
- Priority.
- Deadline.
- Available time.
- User-reported energy or capacity.
- Cycle phase and prediction uncertainty.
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

### Algorithm

The implementation is undecided. Begin by defining requirements and constraints. A rule-based or scoring-based approach may be sufficient. Consider optimization or constraint-satisfaction techniques only if the requirements justify them.

## 6. Feature D — Symptoms and Analytics

Symptoms and analytics support the main features rather than replacing them.

Potential capabilities include:

- Recording symptoms against dates and cycles.
- Summarizing symptom frequency and trends.
- Exploring relationships between self-reported symptoms and cycle phases.
- Using the user's own historical patterns as optional scheduler context.
- Presenting trends without asserting that an association proves causation.

Inspect existing symptom tracking before designing new tables or endpoints.

## 7. Privacy and Responsible Behavior

- Collect only information needed for the features.
- Protect sensitive cycle and symptom information.
- Keep provider API keys on the backend, never in frontend code.
- Avoid sending identifiable or unnecessary personal data to external AI services.
- Clearly distinguish recorded facts from generated suggestions and predictions.
- Give users control over their tasks and recorded data.

## 8. Out of Scope for the Current Plan

ML-based cycle prediction and model training are not planned at this stage.

Prioritize completing, testing, and deploying the existing full-stack application and its three main features before considering additional major capabilities.

## 9. Open Decisions

Maintain an explicit list of unresolved questions, including:

- Final prediction-state API shape.
- Exact Ghost threshold boundaries.
- Nutrition AI provider and generation strategy.
- Nutrition knowledge schema.
- Final task scheduling algorithm.
- Which symptom data should influence scheduling.
- Production hosting and deployment configuration.

Do not silently convert open questions into permanent architecture decisions.