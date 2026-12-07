-- NOTE: herd_model.sql has all of this (the tables events and treatments) and also the new columns of CowDetails and calvings. Run that
-- one; this file is only the events and the treatments part of it, and running both does no harm (every statement checks first).
--
-- Events and treatments of the animals (see Event.kt and Treatment.kt in the app).
-- Run it once in the Supabase SQL editor, after tours_schema.sql (it uses the ranch functions of that file). It is safe to run again.
-- The app works also without it: the events and the treatments are only not read (the health problems of the animal are still
-- the column health_issues of the table CowDetails, until the screens use the events).
--
-- events: ONE table for all the kinds of event. the column type says which kind, and the fields that only that kind has are in the
-- column data (a json object), so a new kind of event does not need a new table. the kinds and their data (the names are the ones of
-- EventJson.kt in the app: do not change them):
--   medical_problem      health_issue_code, diagnosis
--   injury               body_part, cause
--   attack               predator
--   death                cause, photo_url
--   pregnancy            mating_date, sire_id, expected_calving_date, confirmed_at, ended_by_calving_id   (the dates are epoch milliseconds)
--   suspected_abortion   pregnancy_id, confirmed, calving_id
--
-- treatments: a treatment is saved ONCE, also when it was given to a whole group. animal_ids are the animals that got it and event_ids
-- are the events that it treats (an event is "treated" when a treatment points to it, so there is no such flag in the events). the
-- ids are in arrays, so a treatment is one row and one read; the database does not check that an id in an array exists.

create table if not exists public.events (
  id          uuid primary key default gen_random_uuid(),
  ranch_id    uuid not null default public.my_ranch_id() references public.ranches(id),
  animal_id   bigint not null references public."CowDetails"(id) on delete cascade,
  type        text not null check (type in ('medical_problem', 'injury', 'attack', 'death', 'pregnancy', 'suspected_abortion', 'pregnancy_check')), -- pregnancy_check: see pregnancy_check.sql
  status      text not null default 'open' check (status in ('open', 'closed')),
  opened_at   timestamptz not null default now(),
  closed_at   timestamptz,
  description text,
  latitude    double precision,
  longitude   double precision,
  data        jsonb not null default '{}'::jsonb,
  recorded_by text not null default public.auth_email(),
  created_at  timestamptz not null default now(),
  updated_at  timestamptz
);

create index if not exists events_animal_idx on public.events (animal_id, opened_at desc);
create index if not exists events_ranch_idx  on public.events (ranch_id, status);

drop trigger if exists trg_events_touch on public.events;
create trigger trg_events_touch before insert or update on public.events
  for each row execute function public.set_updated_at();

create table if not exists public.treatments (
  id                    uuid primary key default gen_random_uuid(),
  ranch_id              uuid not null default public.my_ranch_id() references public.ranches(id),
  type                  text not null default 'medicine' check (type in ('vaccine', 'medicine', 'pest_control', 'action')),
  treated_at            timestamptz not null default now(),
  product_name          text,
  dose                  text,
  batch_number          text,
  animal_ids            bigint[] not null default '{}',
  group_id              text,
  reason                text,
  health_issue_code     text,
  event_ids             uuid[] not null default '{}',
  administered_by       text,
  treated_until         timestamptz,
  next_dose_date        timestamptz,
  reminder_days_before  integer,
  milk_withdrawal_until timestamptz,
  meat_withdrawal_until timestamptz,
  cost                  numeric(12, 2),
  notes                 text,
  recorded_by           text not null default public.auth_email(),
  created_at            timestamptz not null default now(),
  updated_at            timestamptz
);

create index if not exists treatments_ranch_idx  on public.treatments (ranch_id, treated_at desc);
create index if not exists treatments_animal_idx on public.treatments using gin (animal_ids);
create index if not exists treatments_event_idx  on public.treatments using gin (event_ids);

drop trigger if exists trg_treatments_touch on public.treatments;
create trigger trg_treatments_touch before insert or update on public.treatments
  for each row execute function public.set_updated_at();

-- ---------------------------------------------------------------------------------------------------------------------
-- permissions: members of the ranch read and write the events and the treatments of their ranch, a coordinator / owner may also delete
-- (the same rules as the table calvings)
-- ---------------------------------------------------------------------------------------------------------------------
alter table public.events enable row level security;

drop policy if exists events_select on public.events;
create policy events_select on public.events for select to authenticated
  using (public.is_ranch_member(ranch_id));
drop policy if exists events_insert on public.events;
create policy events_insert on public.events for insert to authenticated
  with check (public.is_ranch_member(ranch_id) and recorded_by = public.auth_email());
drop policy if exists events_update on public.events;
create policy events_update on public.events for update to authenticated
  using (recorded_by = public.auth_email() or public.is_ranch_coordinator(ranch_id))
  with check (public.is_ranch_member(ranch_id));
drop policy if exists events_delete on public.events;
create policy events_delete on public.events for delete to authenticated
  using (public.is_ranch_coordinator(ranch_id));

alter table public.treatments enable row level security;

drop policy if exists treatments_select on public.treatments;
create policy treatments_select on public.treatments for select to authenticated
  using (public.is_ranch_member(ranch_id));
drop policy if exists treatments_insert on public.treatments;
create policy treatments_insert on public.treatments for insert to authenticated
  with check (public.is_ranch_member(ranch_id) and recorded_by = public.auth_email());
drop policy if exists treatments_update on public.treatments;
create policy treatments_update on public.treatments for update to authenticated
  using (recorded_by = public.auth_email() or public.is_ranch_coordinator(ranch_id))
  with check (public.is_ranch_member(ranch_id));
drop policy if exists treatments_delete on public.treatments;
create policy treatments_delete on public.treatments for delete to authenticated
  using (public.is_ranch_coordinator(ranch_id));

-- the table GRANTs (a policy is not enough without them, error 42501)
grant select, insert, update, delete on public.events to authenticated;
grant select, insert, update, delete on public.treatments to authenticated;

-- to check that it exists (two rows are expected):
--   select tablename from pg_tables where schemaname = 'public' and tablename in ('events', 'treatments');
