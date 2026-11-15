-- Convert date columns stored as text to the date type.
--
-- symptom_log.log_date and calendar_event.event_date were stored in the
-- JavaScript toDateString() format, such as 'Sat Jun 27 2026'. The leading
-- weekday is dropped before parsing. cycle_data.last_period was stored as
-- 'YYYY-MM-DD'. Empty strings become NULL.
--
-- PostgreSQL runs this migration in a single transaction, so a value that
-- cannot be parsed fails the migration without changing any data.

ALTER TABLE symptom_log
    ALTER COLUMN log_date TYPE date
    USING to_date(substr(NULLIF(log_date, ''), 5), 'Mon DD YYYY');

ALTER TABLE calendar_event
    ALTER COLUMN event_date TYPE date
    USING to_date(substr(NULLIF(event_date, ''), 5), 'Mon DD YYYY');

ALTER TABLE cycle_data
    ALTER COLUMN last_period TYPE date
    USING NULLIF(last_period, '')::date;
