-- Where the animal was when it was treated ("in the pen", "in the pasture"): a free text of the treatment (Treatment.location in the app).
-- Run it once in the SQL editor, BEFORE treatments with a place are entered. The app works without it, but then a treatment is saved
-- without the place (the treatment is not lost, the place is).

alter table public.treatments
  add column if not exists location text;

-- to check that it exists (1 row is expected):
--   select column_name from information_schema.columns
--    where table_schema = 'public' and table_name = 'treatments' and column_name = 'location';
