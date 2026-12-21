-- How much milk the mother had at a calving (the sheep apps ask for it in a new lambing and in its edit).
-- Run it once in the Supabase SQL editor. Running it again changes nothing.
-- Until it is run, both apps work as before: the calvings are read without the milk, and a milk that is entered is not saved.
--
-- milk_score: a score from 1 (very little) to 5 (a lot); null when it was not recorded

alter table public.calvings
  add column if not exists milk_score smallint;

alter table public.calvings drop constraint if exists calvings_milk_score_check;
alter table public.calvings
  add constraint calvings_milk_score_check check (milk_score between 1 and 5);

-- the API of the server sees the new column at once
notify pgrst, 'reload schema';
