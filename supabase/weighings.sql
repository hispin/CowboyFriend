-- Weighings: one row for every time an animal was weighed (at its birth, at its weaning, or any other time).
-- Run it once in the Supabase SQL editor, after tours_schema.sql (it uses the ranch functions of that file). Running it again changes nothing.
-- Until it is run, a weighing that is saved in the app stays on the phone and is shown as "not sent"; a tap on that banner sends it after the table exists.
--
-- kind: 'birth', 'weaning' or 'regular' (the words are the ones of WeighingKind in Weighing.kt: do not change them)

create table if not exists public.weighings (
  id          uuid primary key default gen_random_uuid(),
  ranch_id    uuid not null default public.my_ranch_id() references public.ranches(id),
  animal_id   bigint not null references public."CowDetails"(id) on delete cascade,
  weighed_at  timestamptz not null default now(),
  weight_kg   numeric(6,1) not null check (weight_kg > 0 and weight_kg <= 5000),
  kind        text not null default 'regular' check (kind in ('birth', 'weaning', 'regular')),
  recorded_by text not null default public.auth_email(),
  created_at  timestamptz not null default now()
);

-- the highest weight is the one of the app (5000, see Weighings.MAX_KG): a table that was made with the older limit gets the new one
alter table public.weighings drop constraint if exists weighings_weight_kg_check;
alter table public.weighings add constraint weighings_weight_kg_check check (weight_kg > 0 and weight_kg <= 5000);

create index if not exists weighings_animal_idx on public.weighings (animal_id, weighed_at desc);
create index if not exists weighings_ranch_idx  on public.weighings (ranch_id, weighed_at desc);

-- ---------------------------------------------------------------------------------------------------------------------
-- permissions: members of the ranch read and write the weighings of their ranch; the one who recorded a weighing, or a
-- coordinator / owner, may correct or delete it (a wrong number is deleted in the app and entered again)
-- ---------------------------------------------------------------------------------------------------------------------
alter table public.weighings enable row level security;

drop policy if exists weighings_select on public.weighings;
create policy weighings_select on public.weighings for select to authenticated
  using (public.is_ranch_member(ranch_id));
drop policy if exists weighings_insert on public.weighings;
create policy weighings_insert on public.weighings for insert to authenticated
  with check (public.is_ranch_member(ranch_id) and recorded_by = public.auth_email());
drop policy if exists weighings_update on public.weighings;
create policy weighings_update on public.weighings for update to authenticated
  using (recorded_by = public.auth_email() or public.is_ranch_coordinator(ranch_id))
  with check (public.is_ranch_member(ranch_id));
drop policy if exists weighings_delete on public.weighings;
create policy weighings_delete on public.weighings for delete to authenticated
  using (recorded_by = public.auth_email() or public.is_ranch_coordinator(ranch_id));

-- the table GRANTs (a policy is not enough without them, error 42501)
grant select, insert, update, delete on public.weighings to authenticated;
