-- The new model of the herd: every column and table that the new classes of the app need (Cow, Mom, Calf, Calving, Event, Treatment).
-- Run it once in the Supabase SQL editor, after tours_schema.sql and calvings.sql (it uses the ranch functions of the first and the table
-- of the second). It is safe to run again: every statement checks first.
-- The app works also without it: it only does not read these columns and tables yet (the fields are kept on the phone only), and
-- the health problems of the animal are still the column health_issues of the table CowDetails.
--
-- the parts:
--   1. "CowDetails": how the animal came to the herd (origin, purchase), the electronic tag, the group, the calvings before it came, the weaning day
--   2. calvings: the father, the size of the litter, the place and the notes, and an abortion as an outcome
--   3. events: ONE table for all the kinds of event (a medical problem, an injury, an attack, a death, a pregnancy, a suspected abortion)
--   4. treatments: a treatment is saved ONCE, also when it was given to a whole group
--   5. the permissions of the two new tables
--
-- the names of the columns, of the kinds of event and of the fields in the column data are the ones of the classes of the app
-- (Cow.kt, Mom.kt, Calf.kt, PurchaseInfo.kt, Origin.kt, Calving.kt, EventJson.kt, TreatmentJson.kt): do not change them. every date that
-- is new is a timestamptz (like created_at and calved_at), and not milliseconds like last_seen_at

-- ---------------------------------------------------------------------------------------------------------------------
-- 1. the animals: "CowDetails"
-- ---------------------------------------------------------------------------------------------------------------------
-- origin: how the animal came to the herd. null = not known (the animals that are in the app already: an animal that was added as a grown
-- cow was not necessarily born in the herd, so nothing is assumed)
alter table public."CowDetails"
  add column if not exists origin text check (origin in ('born_in_herd', 'purchased'));

-- the birth date (created_at) is an estimate of the age and not a known day
alter table public."CowDetails"
  add column if not exists birth_date_estimated boolean not null default false;

-- a bought animal: from whom, when and for how much (all empty for an animal that was not bought)
alter table public."CowDetails"
  add column if not exists purchase_seller text,
  add column if not exists purchase_date   timestamptz,
  add column if not exists purchase_price  numeric(12, 2);

-- the electronic tag (the chip), as it is read; the group of the animal now (the id as text: there is no table of groups yet)
alter table public."CowDetails"
  add column if not exists electronic_tag text,
  add column if not exists group_id       text;

-- a mother: how many times she calved before she came to the herd (they have no rows in the table calvings). null = not known
alter table public."CowDetails"
  add column if not exists calvings_before_arrival integer check (calvings_before_arrival >= 0);

-- a calf: the day it was weaned (null while it is not weaned). the state "a mother that raises a calf" is worked out from it
alter table public."CowDetails"
  add column if not exists weaned_at timestamptz;

-- the chip and the group are looked up (not unique: a chip that was typed twice must not stop the save)
create index if not exists cowdetails_electronic_tag_idx on public."CowDetails" (electronic_tag) where electronic_tag is not null;
create index if not exists cowdetails_group_idx          on public."CowDetails" (group_id) where group_id is not null;

-- ---------------------------------------------------------------------------------------------------------------------
-- 2. the calvings
-- ---------------------------------------------------------------------------------------------------------------------
-- the father (a bull, or a ram): the id of his row, empty when it is not known or when he was deleted
alter table public.calvings
  add column if not exists sire_id bigint references public."CowDetails"(id) on delete set null;

-- how many were born: 1 a single, 2 twins, 3 triplets (the table holds one calf in a row, so for now every row is 1)
alter table public.calvings
  add column if not exists litter_size smallint not null default 1 check (litter_size between 1 and 6);

-- where the calving was found, and a free note (written or dictated)
alter table public.calvings
  add column if not exists latitude  double precision,
  add column if not exists longitude double precision,
  add column if not exists notes     text;

-- an abortion is recorded as a calving without a calf ('aborted'), next to 'alive' and 'dead'
alter table public.calvings drop constraint if exists calvings_calf_outcome_check;
alter table public.calvings
  add constraint calvings_calf_outcome_check check (calf_outcome in ('alive', 'dead', 'aborted'));

create index if not exists calvings_sire_idx on public.calvings (sire_id) where sire_id is not null;

-- ---------------------------------------------------------------------------------------------------------------------
-- 3. the events
-- ---------------------------------------------------------------------------------------------------------------------
-- the column type says which kind, and the fields that only that kind has are in the column data (a json object), so a new kind of event
-- does not need a new table. the kinds and their data:
--   medical_problem      health_issue_code, diagnosis
--   injury               body_part, cause
--   attack               predator
--   death                cause, photo_url
--   pregnancy            mating_date, sire_id, expected_calving_date, confirmed_at, ended_by_calving_id   (the dates are epoch milliseconds)
--   suspected_abortion   pregnancy_id, confirmed, calving_id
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

-- ---------------------------------------------------------------------------------------------------------------------
-- 4. the treatments
-- ---------------------------------------------------------------------------------------------------------------------
-- animal_ids are the animals that got the treatment and event_ids are the events that it treats (an event is "treated" when a treatment
-- points to it, so there is no such flag in the events). the ids are in arrays, so a treatment is one row and one read; the database does
-- not check that an id in an array exists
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
-- 5. the permissions of the two new tables: members of the ranch read and write the events and the treatments of their ranch, a coordinator
-- or an owner may also delete (the same rules as the table calvings). the new columns of the old tables are covered by the permissions that
-- those tables have already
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

-- ---------------------------------------------------------------------------------------------------------------------
-- to check that it all exists (run each query by itself):
--   9 rows are expected:
--     select column_name from information_schema.columns
--      where table_schema = 'public' and table_name = 'CowDetails'
--        and column_name in ('origin', 'birth_date_estimated', 'purchase_seller', 'purchase_date', 'purchase_price',
--                            'electronic_tag', 'group_id', 'calvings_before_arrival', 'weaned_at');
--   5 rows are expected:
--     select column_name from information_schema.columns
--      where table_schema = 'public' and table_name = 'calvings'
--        and column_name in ('sire_id', 'litter_size', 'latitude', 'longitude', 'notes');
--   2 rows are expected:
--     select tablename from pg_tables where schemaname = 'public' and tablename in ('events', 'treatments');
-- ---------------------------------------------------------------------------------------------------------------------
