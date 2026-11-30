-- The shared data of a farm and the protection of its owners. Run it in the Supabase SQL editor, after tours_schema.sql and cow_stages.sql (it can be run
-- also without cow_stages.sql). It is safe to run again: nothing is made or copied twice. The whole script is one transaction: all of it or nothing.
--
-- 1. the name of the farm and the items of its map (gates, pens, bones) belong to the farm (the table ranches), so the owner and the coordinators share
--    them. until now they were kept by the e-mail of the user (the table UsersInfo); the ones of the owner are copied to the farm once.
--    a user with an older version of the app still reads and writes UsersInfo: update the app on all the phones of a farm together.
-- 2. a coordinator manages the members of the farm, but cannot add, change or remove an owner, and cannot make anyone (himself too) an owner.

begin;

-- ---------------------------------------------------------------------------------------------------------------------
-- 1. the items of the map and the name of the farm
-- ---------------------------------------------------------------------------------------------------------------------
alter table public.ranches add column if not exists map_element jsonb;

-- the marks of the copies that were done (the table of cow_stages.sql, made here when it does not exist)
create table if not exists public.migration_marks (name text primary key, made_at timestamptz not null default now());
alter table public.migration_marks enable row level security;

do $$
begin
  if not exists (select 1 from public.migration_marks where name = 'farm_data_v1') then
    -- the items of the owner become the items of the farm
    update public.ranches r
       set map_element = u.map_element::text::jsonb
      from public.ranch_members m
      join public."UsersInfo" u on lower(u.email) = lower(m.user_email)
     where m.ranch_id = r.id and m.role = 'owner' and r.map_element is null and u.map_element is not null;

    -- the name that the owner sees today becomes the name of the farm
    update public.ranches r
       set name = btrim(u.name)
      from public.ranch_members m
      join public."UsersInfo" u on lower(u.email) = lower(m.user_email)
     where m.ranch_id = r.id and m.role = 'owner' and btrim(coalesce(u.name, '')) <> '';

    insert into public.migration_marks (name) values ('farm_data_v1');
  end if;
end $$;

-- ---------------------------------------------------------------------------------------------------------------------
-- 2. the protection of the owners
-- ---------------------------------------------------------------------------------------------------------------------
-- is the logged in user an owner of the ranch (SECURITY DEFINER so the policies of ranch_members do not call themselves forever)
create or replace function public.is_ranch_owner(p_ranch uuid) returns boolean
language sql stable security definer set search_path = public as $$
  select exists (
    select 1 from public.ranch_members m
    where m.ranch_id = p_ranch and lower(m.user_email) = public.auth_email() and m.role = 'owner'
  )
$$;
revoke execute on function public.is_ranch_owner(uuid) from public, anon;
grant execute on function public.is_ranch_owner(uuid) to authenticated;

-- the old policy let a coordinator write every row, also the row of the owner. policies are added together (OR), so it has to be removed
drop policy if exists ranch_members_write on public.ranch_members;

-- an owner writes every row of the farm; a coordinator only rows that are not of an owner, and cannot turn a row into an owner
drop policy if exists ranch_members_insert on public.ranch_members;
create policy ranch_members_insert on public.ranch_members for insert to authenticated
  with check (public.is_ranch_owner(ranch_id) or (public.is_ranch_coordinator(ranch_id) and role <> 'owner'));

drop policy if exists ranch_members_update on public.ranch_members;
create policy ranch_members_update on public.ranch_members for update to authenticated
  using (public.is_ranch_owner(ranch_id) or (public.is_ranch_coordinator(ranch_id) and role <> 'owner'))
  with check (public.is_ranch_owner(ranch_id) or (public.is_ranch_coordinator(ranch_id) and role <> 'owner'));

drop policy if exists ranch_members_delete on public.ranch_members;
create policy ranch_members_delete on public.ranch_members for delete to authenticated
  using (public.is_ranch_owner(ranch_id) or (public.is_ranch_coordinator(ranch_id) and role <> 'owner'));

commit;

-- the app sees the new column at once
notify pgrst, 'reload schema';

-- to check: four rows are expected (select, insert, update, delete), and no ranch_members_write
select policyname, cmd from pg_policies where schemaname = 'public' and tablename = 'ranch_members' order by cmd;
