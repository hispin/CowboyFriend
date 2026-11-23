-- Grazing areas (pastures) drawn on the map. Run it once in the Supabase SQL editor, after tours_schema.sql (it uses the ranch functions of that file).
-- It is safe to run again. The app works also without it: the pastures are kept on the phone and are sent when the table exists.
--
-- stage 1: only the areas. later stages add the groups (a group is assigned to a pasture), the pasture of a cow, and the rotation (the history of
-- which group was in which pasture, from and to when).
--
-- points: the corners of the area in order, as a json array of [latitude, longitude] pairs, for example [[32.94,35.79],[32.95,35.79],[32.95,35.80]].
-- the areas of a ranch must not overlap: the app checks it when an area is saved (a database check of overlapping polygons needs PostGIS and is not used).
-- an area that is not used any more can be archived (archived = true) so the history of the rotation (a later stage) still points to it.

create table if not exists public.pastures (
  id          uuid primary key default gen_random_uuid(),
  ranch_id    uuid not null default public.my_ranch_id() references public.ranches(id),
  name        text not null,
  color       text not null default '#3F7C74',
  points      jsonb not null default '[]'::jsonb,
  notes       text,
  archived    boolean not null default false,
  recorded_by text not null default public.auth_email(),
  created_at  timestamptz not null default now(),
  updated_at  timestamptz
);

create index if not exists pastures_ranch_idx on public.pastures (ranch_id, archived);

drop trigger if exists trg_pastures_touch on public.pastures;
create trigger trg_pastures_touch before insert or update on public.pastures
  for each row execute function public.set_updated_at();

-- ---------------------------------------------------------------------------------------------------------------------
-- permissions: the members of the ranch read, add, change and delete the pastures of their ranch (an area is map data, like the gates)
-- ---------------------------------------------------------------------------------------------------------------------
alter table public.pastures enable row level security;

drop policy if exists pastures_select on public.pastures;
create policy pastures_select on public.pastures for select to authenticated
  using (public.is_ranch_member(ranch_id));
drop policy if exists pastures_insert on public.pastures;
create policy pastures_insert on public.pastures for insert to authenticated
  with check (public.is_ranch_member(ranch_id) and recorded_by = public.auth_email());
drop policy if exists pastures_update on public.pastures;
create policy pastures_update on public.pastures for update to authenticated
  using (public.is_ranch_member(ranch_id))
  with check (public.is_ranch_member(ranch_id));
drop policy if exists pastures_delete on public.pastures;
create policy pastures_delete on public.pastures for delete to authenticated
  using (public.is_ranch_member(ranch_id));

-- the table GRANTs (a policy is not enough without them, error 42501)
grant select, insert, update, delete on public.pastures to authenticated;

-- to check that it exists (one row is expected):
--   select tablename from pg_tables where schemaname = 'public' and tablename = 'pastures';
