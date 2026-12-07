-- A pregnancy check as a kind of event (see PregnancyCheck.kt and EventJson.kt in the app).
-- Run it once in the Supabase SQL editor, after herd_model.sql (or events.sql). It is safe to run again.
-- Until it is run, a check that is recorded stays on the phone and is shown as "not sent"; the change of the pregnancy itself is sent.
--
--   type pregnancy_check, data: { "result": "pregnant" | "empty" | "unclear" }   (the day of the check is opened_at, and it is closed from the start)

alter table public.events drop constraint if exists events_type_check;
alter table public.events add constraint events_type_check
  check (type in ('medical_problem', 'injury', 'attack', 'death', 'pregnancy', 'suspected_abortion', 'pregnancy_check'));

-- to check: the definition has to contain pregnancy_check
--   select pg_get_constraintdef(oid) from pg_constraint where conname = 'events_type_check';
