-- A fourth kind of treatment: pest control (ticks, flies, worms). Run it once in the Supabase SQL editor, after events.sql / herd_model.sql.
-- It is safe to run again. Until it runs, a pest control treatment stays on the phone as "not sent"; it is sent when the user taps retry.

alter table public.treatments
  drop constraint if exists treatments_type_check;

alter table public.treatments
  add constraint treatments_type_check check (type in ('vaccine', 'medicine', 'pest_control', 'action'));
