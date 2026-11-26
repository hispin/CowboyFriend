-- The grazing area (pasture) that an animal is in. Run it once in the Supabase SQL editor, after pastures.sql (the column points to its table).
-- It is safe to run again. Until it runs, the app keeps the choice on the phone and the change waits as "not sent"; it is sent when the user taps retry.

alter table public."CowDetails"
  add column if not exists pasture_id uuid references public.pastures(id) on delete set null;

create index if not exists cowdetails_pasture_idx on public."CowDetails" (pasture_id);

-- the API of the server sees the new column at once
notify pgrst, 'reload schema';
