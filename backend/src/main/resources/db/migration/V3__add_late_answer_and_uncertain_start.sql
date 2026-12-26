-- Visitor input for Milestone 3 (PROJECT_SPEC.md Section 4).
--
-- late_confirmed_on: the date the visitor answered "still late" to the
-- Ghost prompt for this cycle. NULL when there is no answer.
--
-- start_date_uncertain: the visitor ticked "not sure about this date" when
-- logging this cycle's start. Existing cycles get false.
--
-- Both columns are added without rewriting existing values.

ALTER TABLE cycle_history
    ADD COLUMN late_confirmed_on date;

ALTER TABLE cycle_history
    ADD COLUMN start_date_uncertain boolean DEFAULT false NOT NULL;
