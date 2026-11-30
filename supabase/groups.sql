-- Groups of animals: the animals that are kept and treated together (one group for an animal at a time), and the history of their moves.
-- Run it once in the Supabase SQL editor, after tours_schema.sql, pastures.sql and cow_pasture.sql. It is safe to run again.
-- Until it runs, a group that is made in the app stays on the phone as "not sent"; it is sent when the user taps retry after the script ran.

-- ---------------------------------------------------------------------------------------------------------------------
-- 1. the groups
-- ---------------------------------------------------------------------------------------------------------------------
-- kind: 'herd', 'calving', 'calves', 'treatment' (the words of GroupKind in CowGroup.kt: do not change them)
create table if not exists public.cow_groups (
  id            uuid primary key default gen_random_uuid(),
  ranch_id      uuid not null default public.my_ranch_id() references public.ranches(id),
  name          text not null,
  kind          text not null default 'herd' check (kind in ('herd', 'calving', 'calves', 'treatment')),
  color         text not null default '#B5451D',
  pasture_id    uuid references public.pastures(id) on delete set null,
  season        integer,                 -- the calving season of a calving group
  archived      boolean not null default false,
  pasture_since timestamptz,             -- when the group moved to its pasture (the clock of the phone)
  archived_at   timestamptz,
  recorded_by   text default public.auth_email(),
  created_at    timestamptz not null default now(),
  updated_at    timestamptz
);

create index if not exists cow_groups_ranch_idx on public.cow_groups (ranch_id, archived);

drop trigger if exists trg_cow_groups_touch on public.cow_groups;
create trigger trg_cow_groups_touch before insert or update on public.cow_groups
  for each row execute function public.set_updated_at();

-- ---------------------------------------------------------------------------------------------------------------------
-- 2. the group of an animal
-- ---------------------------------------------------------------------------------------------------------------------
-- group_id exists since herd_model.sql as text; it holds the id of a row of cow_groups. group_since: when the animal moved (the clock of the phone)
alter table public."CowDetails"
  add column if not exists group_id    text,
  add column if not exists group_since timestamptz;

create index if not exists cowdetails_group_idx on public."CowDetails" (group_id) where group_id is not null;

-- names that were typed in the old free text field "group" become groups of their ranch
insert into public.cow_groups (ranch_id, name)
select distinct c.ranch_id, btrim(c.group_id)
from public."CowDetails" c
where c.ranch_id is not null and btrim(coalesce(c.group_id, '')) <> ''
  and c.group_id !~ '^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$'
  and not exists (select 1 from public.cow_groups g where g.ranch_id = c.ranch_id and g.name = btrim(c.group_id));

update public."CowDetails" c
   set group_id = g.id::text
  from public.cow_groups g
 where g.ranch_id = c.ranch_id and g.name = btrim(c.group_id)
   and c.group_id !~ '^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$';

-- ---------------------------------------------------------------------------------------------------------------------
-- 3. the history: a group that was made, moved to a pasture, removed or brought back, and an animal that moved between groups
-- ---------------------------------------------------------------------------------------------------------------------
-- no foreign keys to the animal and the groups: the history stays after they are deleted
create table if not exists public.group_log (
  id           bigint generated always as identity primary key,
  ranch_id     uuid not null references public.ranches(id),
  kind         text not null,
  group_id     uuid,                     -- the group of the line; for an animal: the group it moved to (null: out of any group)
  animal_id    bigint,
  from_group   uuid,
  from_pasture uuid,
  to_pasture   uuid,
  happened_at  timestamptz not null default now(),
  recorded_by  text default public.auth_email()
);

create index if not exists group_log_ranch_idx on public.group_log (ranch_id, happened_at desc);

-- the kinds of a line ('restored': a removal that was taken back). replaced on every run, so a table of an earlier run takes a new kind too
alter table public.group_log drop constraint if exists group_log_kind_check;
alter table public.group_log add constraint group_log_kind_check check (kind in ('created', 'pasture', 'archived', 'restored', 'animal'));

create or replace function public.log_cow_group() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  if tg_op = 'INSERT' then
    insert into public.group_log (ranch_id, kind, group_id, to_pasture, happened_at)
    values (new.ranch_id, 'created', new.id, new.pasture_id, new.created_at);
  else
    if new.pasture_id is distinct from old.pasture_id then
      insert into public.group_log (ranch_id, kind, group_id, from_pasture, to_pasture, happened_at)
      values (new.ranch_id, 'pasture', new.id, old.pasture_id, new.pasture_id, coalesce(new.pasture_since, now()));
    end if;
    if new.archived and not old.archived then
      insert into public.group_log (ranch_id, kind, group_id, happened_at)
      values (new.ranch_id, 'archived', new.id, coalesce(new.archived_at, now()));
    end if;
    if old.archived and not new.archived then
      insert into public.group_log (ranch_id, kind, group_id, happened_at)
      values (new.ranch_id, 'restored', new.id, now());
    end if;
  end if;
  return null;
end
$$;

drop trigger if exists trg_cow_groups_log on public.cow_groups;
create trigger trg_cow_groups_log after insert or update on public.cow_groups
  for each row execute function public.log_cow_group();

-- an animal that died or left the herd goes out of its group. (the columns are read through jsonb, so an older table without them still works)
create or replace function public.cow_group_leave() returns trigger
language plpgsql as $$
begin
  if new.group_id is not null and (
       (coalesce(to_jsonb(new) ->> 'corpse', 'false') = 'true' and coalesce(to_jsonb(old) ->> 'corpse', 'false') <> 'true')
       or (to_jsonb(new) ->> 'left_at' is not null and to_jsonb(old) ->> 'left_at' is null)
     ) then
    new.group_id := null;
    new.group_since := now();
  end if;
  return new;
end
$$;

drop trigger if exists trg_cow_group_leave on public."CowDetails";
create trigger trg_cow_group_leave before update on public."CowDetails"
  for each row execute function public.cow_group_leave();

create or replace function public.log_animal_group() returns trigger
language plpgsql security definer set search_path = public as $$
declare
  v_uuid constant text := '^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$';
begin
  if new.group_id is distinct from old.group_id and new.ranch_id is not null then
    insert into public.group_log (ranch_id, kind, animal_id, group_id, from_group, happened_at)
    values (new.ranch_id, 'animal', new.id,
            case when new.group_id ~ v_uuid then new.group_id::uuid end,
            case when old.group_id ~ v_uuid then old.group_id::uuid end,
            case when new.group_since is distinct from old.group_since then coalesce(new.group_since, now()) else now() end);
  end if;
  return null;
end
$$;

drop trigger if exists trg_cow_group_log on public."CowDetails";
create trigger trg_cow_group_log after update on public."CowDetails"
  for each row execute function public.log_animal_group();

-- ---------------------------------------------------------------------------------------------------------------------
-- 4. permissions: the members of the ranch read, add and change its groups (a group is removed by archiving it); the history is only read,
-- it is written by the triggers
-- ---------------------------------------------------------------------------------------------------------------------
alter table public.cow_groups enable row level security;
alter table public.group_log  enable row level security;

drop policy if exists cow_groups_select on public.cow_groups;
create policy cow_groups_select on public.cow_groups for select to authenticated
  using (public.is_ranch_member(ranch_id));
drop policy if exists cow_groups_insert on public.cow_groups;
create policy cow_groups_insert on public.cow_groups for insert to authenticated
  with check (public.is_ranch_member(ranch_id));
drop policy if exists cow_groups_update on public.cow_groups;
create policy cow_groups_update on public.cow_groups for update to authenticated
  using (public.is_ranch_member(ranch_id))
  with check (public.is_ranch_member(ranch_id));

drop policy if exists group_log_select on public.group_log;
create policy group_log_select on public.group_log for select to authenticated
  using (public.is_ranch_member(ranch_id));

-- the table GRANTs (a policy is not enough without them, error 42501)
grant select, insert, update on public.cow_groups to authenticated;
grant select on public.group_log to authenticated;

-- the API of the server sees the new tables and column at once
notify pgrst, 'reload schema';
