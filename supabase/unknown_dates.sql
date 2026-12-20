-- A birth or a calving whose day is not known: the two columns may be empty (null). Run it once in the Supabase SQL editor; it is safe to run again.
-- No row is changed. A row that is written without saying the day still gets the default of the column, as before.
--
--   "CowDetails".created_at   the birth date of the animal (null: the age is not known)
--   calvings.calved_at        the day of the calving (null: the day is not known)
--
-- NOTE: a version of the phone app that does not know about an empty calving day shows it in the list of the calvings as 01/01/70.

alter table public."CowDetails" alter column created_at drop not null;
alter table public.calvings     alter column calved_at  drop not null;

-- to check: 2 rows are expected, both with YES
select table_name, column_name, is_nullable
from information_schema.columns
where table_schema = 'public' and (table_name, column_name) in (('CowDetails', 'created_at'), ('calvings', 'calved_at'));
