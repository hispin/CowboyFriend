-- Realtime for the list of the cows: a change of a cow on the server (another phone of the user, or the SQL editor) reaches the open app at once,
-- and is not seen only when the list is loaded (see CowRealtime.kt in the app).
-- Run it once in the Supabase SQL editor. It is safe to run again.
-- The app works also without it: the list is loaded as before, it only does not follow the changes while the screen is open.
--
-- the changes are sent to a user only for the rows that the policy of the table lets him read (the policies of tours_schema.sql)

do $$
begin
  -- the table must be in the publication that Realtime reads from
  if not exists (
    select 1 from pg_publication_tables
    where pubname = 'supabase_realtime' and schemaname = 'public' and tablename = 'CowDetails'
  ) then
    alter publication supabase_realtime add table public."CowDetails";
  end if;
end
$$;

-- to check that it is on (one row is expected):
--   select * from pg_publication_tables where pubname = 'supabase_realtime' and tablename = 'CowDetails';
-- to turn it off:
--   alter publication supabase_realtime drop table public."CowDetails";
