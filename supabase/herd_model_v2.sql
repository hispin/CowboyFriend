-- The herd model, second part: what has to be fixed in the tables of herd_model.sql before data piles up in them.
-- Run it once in the Supabase SQL editor, AFTER herd_model.sql (and health_to_events.sql if you run it). It is safe to run again.
-- The app of today works with it and without it: nothing in this script removes or renames a column that the app reads.
--
-- the parts:
--   1. who may change an event, a treatment or a calving: any member of the ranch (before, only the one who wrote it or a coordinator, so a worker
--      could not close the event that another worker opened). deleting stays for a coordinator
--   2. calving_calves: the calves of a calving (a calving with twins is ONE calving with two calves), instead of one calf_id in a row
--   3. treatment_animals and treatment_events: the animals and the events of a treatment, with the database checking that they exist
--   4. rules that the database keeps: a closed event has a day, and an animal has one open pregnancy at most
--
-- the columns that this script makes less important stay for now, so the app of today and the older versions do not break: calvings.calf_id
-- (kept in step with calving_calves by a trigger) and treatments.animal_ids / event_ids (kept in step with the two link tables by a trigger).
-- when the app reads and writes the link tables, those columns can be dropped.

-- ---------------------------------------------------------------------------------------------------------------------
-- 1. who may change what: any member of the ranch
-- ---------------------------------------------------------------------------------------------------------------------
drop policy if exists events_update on public.events;
create policy events_update on public.events for update to authenticated
  using (public.is_ranch_member(ranch_id))
  with check (public.is_ranch_member(ranch_id));

drop policy if exists treatments_update on public.treatments;
create policy treatments_update on public.treatments for update to authenticated
  using (public.is_ranch_member(ranch_id))
  with check (public.is_ranch_member(ranch_id));

drop policy if exists calvings_update on public.calvings;
create policy calvings_update on public.calvings for update to authenticated
  using (public.is_ranch_member(ranch_id))
  with check (public.is_ranch_member(ranch_id));

-- ---------------------------------------------------------------------------------------------------------------------
-- 2. the calves of a calving
-- ---------------------------------------------------------------------------------------------------------------------
-- one row for every calf of a calving. the calving itself is one row of calvings, with litter_size = how many were born. a calf that was
-- born dead has no row in "CowDetails", so it has no row here (the calving says it in calf_outcome and litter_size)
create table if not exists public.calving_calves (
  calving_id uuid   not null references public.calvings(id) on delete cascade,
  calf_id    bigint not null references public."CowDetails"(id) on delete cascade,
  ranch_id   uuid   not null default public.my_ranch_id() references public.ranches(id),
  primary key (calving_id, calf_id)
);

create index if not exists calving_calves_calf_idx  on public.calving_calves (calf_id);
create index if not exists calving_calves_ranch_idx on public.calving_calves (ranch_id);

-- the calvings that are saved already: their calf
insert into public.calving_calves (calving_id, calf_id, ranch_id)
select v.id, v.calf_id, v.ranch_id
from public.calvings v
where v.calf_id is not null
on conflict do nothing;

-- a calving that is written with only calf_id (the app of today, the older versions) gets its row in calving_calves by itself; a calf that
-- was changed is moved
create or replace function public.sync_calving_calf() returns trigger
language plpgsql as $$
begin
  if tg_op = 'UPDATE' and old.calf_id is distinct from new.calf_id and old.calf_id is not null then
    delete from public.calving_calves where calving_id = new.id and calf_id = old.calf_id;
  end if;
  if new.calf_id is not null then
    insert into public.calving_calves (calving_id, calf_id, ranch_id)
    values (new.id, new.calf_id, new.ranch_id)
    on conflict do nothing;
  end if;
  return new;
end
$$;

drop trigger if exists trg_calving_calf_sync on public.calvings;
create trigger trg_calving_calf_sync after insert or update of calf_id on public.calvings
  for each row execute function public.sync_calving_calf();

-- ---------------------------------------------------------------------------------------------------------------------
-- 3. the animals and the events of a treatment
-- ---------------------------------------------------------------------------------------------------------------------
create table if not exists public.treatment_animals (
  treatment_id uuid   not null references public.treatments(id) on delete cascade,
  animal_id    bigint not null references public."CowDetails"(id) on delete cascade,
  ranch_id     uuid   not null default public.my_ranch_id() references public.ranches(id),
  primary key (treatment_id, animal_id)
);

create table if not exists public.treatment_events (
  treatment_id uuid not null references public.treatments(id) on delete cascade,
  event_id     uuid not null references public.events(id) on delete cascade,
  ranch_id     uuid not null default public.my_ranch_id() references public.ranches(id),
  primary key (treatment_id, event_id)
);

-- "which treatments did this animal get" and "is this event treated" are looked up by the second column
create index if not exists treatment_animals_animal_idx on public.treatment_animals (animal_id);
create index if not exists treatment_events_event_idx   on public.treatment_events (event_id);
create index if not exists treatment_animals_ranch_idx  on public.treatment_animals (ranch_id);
create index if not exists treatment_events_ranch_idx   on public.treatment_events (ranch_id);

-- the treatments that are saved already: their arrays become rows (an id that does not exist any more is left out)
insert into public.treatment_animals (treatment_id, animal_id, ranch_id)
select t.id, a.id, t.ranch_id
from public.treatments t
join public."CowDetails" a on a.id = any(t.animal_ids)
on conflict do nothing;

insert into public.treatment_events (treatment_id, event_id, ranch_id)
select t.id, e.id, t.ranch_id
from public.treatments t
join public.events e on e.id = any(t.event_ids)
on conflict do nothing;

-- a treatment that is written with the arrays (the app of today, the SQL editor) gets its rows in the two tables by itself: they are
-- made again from the arrays every time the arrays change
create or replace function public.sync_treatment_links() returns trigger
language plpgsql as $$
begin
  delete from public.treatment_animals where treatment_id = new.id;
  insert into public.treatment_animals (treatment_id, animal_id, ranch_id)
  select new.id, a.id, new.ranch_id from public."CowDetails" a where a.id = any(new.animal_ids)
  on conflict do nothing;

  delete from public.treatment_events where treatment_id = new.id;
  insert into public.treatment_events (treatment_id, event_id, ranch_id)
  select new.id, e.id, new.ranch_id from public.events e where e.id = any(new.event_ids)
  on conflict do nothing;
  return new;
end
$$;

drop trigger if exists trg_treatment_links_sync on public.treatments;
create trigger trg_treatment_links_sync after insert or update of animal_ids, event_ids on public.treatments
  for each row execute function public.sync_treatment_links();

-- the permissions of the three link tables: members of the ranch read, add and remove the rows of their ranch (a row is never changed)
alter table public.calving_calves enable row level security;
alter table public.treatment_animals enable row level security;
alter table public.treatment_events enable row level security;

drop policy if exists calving_calves_select on public.calving_calves;
create policy calving_calves_select on public.calving_calves for select to authenticated
  using (public.is_ranch_member(ranch_id));
drop policy if exists calving_calves_insert on public.calving_calves;
create policy calving_calves_insert on public.calving_calves for insert to authenticated
  with check (public.is_ranch_member(ranch_id));
drop policy if exists calving_calves_delete on public.calving_calves;
create policy calving_calves_delete on public.calving_calves for delete to authenticated
  using (public.is_ranch_member(ranch_id));

drop policy if exists treatment_animals_select on public.treatment_animals;
create policy treatment_animals_select on public.treatment_animals for select to authenticated
  using (public.is_ranch_member(ranch_id));
drop policy if exists treatment_animals_insert on public.treatment_animals;
create policy treatment_animals_insert on public.treatment_animals for insert to authenticated
  with check (public.is_ranch_member(ranch_id));
drop policy if exists treatment_animals_delete on public.treatment_animals;
create policy treatment_animals_delete on public.treatment_animals for delete to authenticated
  using (public.is_ranch_member(ranch_id));

drop policy if exists treatment_events_select on public.treatment_events;
create policy treatment_events_select on public.treatment_events for select to authenticated
  using (public.is_ranch_member(ranch_id));
drop policy if exists treatment_events_insert on public.treatment_events;
create policy treatment_events_insert on public.treatment_events for insert to authenticated
  with check (public.is_ranch_member(ranch_id));
drop policy if exists treatment_events_delete on public.treatment_events;
create policy treatment_events_delete on public.treatment_events for delete to authenticated
  using (public.is_ranch_member(ranch_id));

grant select, insert, delete on public.calving_calves     to authenticated;
grant select, insert, delete on public.treatment_animals  to authenticated;
grant select, insert, delete on public.treatment_events   to authenticated;

-- ---------------------------------------------------------------------------------------------------------------------
-- 4. rules that the database keeps
-- ---------------------------------------------------------------------------------------------------------------------
-- an event is closed exactly when it has the day it was closed (the app always sets both). if this fails, an event that was changed by hand
-- has only one of them: find it with
--   select id, type, status, closed_at from public.events where (status = 'closed') <> (closed_at is not null);
alter table public.events drop constraint if exists events_closed_has_day;
alter table public.events
  add constraint events_closed_has_day check ((status = 'closed') = (closed_at is not null));

-- an animal has one open pregnancy at most. (two phones that open one at the same time: the second is refused, and its change stays in the
-- list of the failed changes of that phone, which is what is wanted: it is the same pregnancy). if this fails, an animal has two open
-- pregnancies: close one of them
--   select animal_id, count(*) from public.events where type = 'pregnancy' and status = 'open' group by animal_id having count(*) > 1;
create unique index if not exists events_one_open_pregnancy
  on public.events (animal_id) where type = 'pregnancy' and status = 'open';

-- ---------------------------------------------------------------------------------------------------------------------
-- to check that it all exists (run each query by itself):
--   3 rows are expected:
--     select tablename from pg_tables where schemaname = 'public'
--      and tablename in ('calving_calves', 'treatment_animals', 'treatment_events');
--   the calves of the calvings that have a calf (the two numbers are expected to be the same):
--     select (select count(*) from public.calvings where calf_id is not null) as in_calvings,
--            (select count(*) from public.calving_calves) as in_calving_calves;
--   the policy that lets any member change an event (the text of the policy has no recorded_by):
--     select policyname, qual from pg_policies where tablename in ('events', 'treatments', 'calvings') and cmd = 'UPDATE';
-- ---------------------------------------------------------------------------------------------------------------------
