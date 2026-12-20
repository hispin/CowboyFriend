-- The management of the farms and the users (the tab "ניהול" of the desktop app). Run it in the Supabase SQL editor, after tours_schema.sql, farm_access.sql
-- and left_herd.sql. It is safe to run again. The whole script is one transaction: all of it or nothing.
--
-- who may manage: only the users in the table app_admins. nobody can write it from an app; to add a manager, add a row here in the SQL editor.
-- how it works: the app calls the Edge Function farm-admin (functions/farm-admin/index.ts), which checks who is calling and then calls the functions below.
-- the functions below can be called only with the service_role key, which stays on the server.
--
-- after farms were made here, do not run the part "migration of the existing data" of tours_schema.sql again: it makes a farm for every row of UsersInfo
-- that has none, also for a cowboy of another farm.

begin;

-- ---------------------------------------------------------------------------------------------------------------------
-- 1. the managers, the log, and the new columns
-- ---------------------------------------------------------------------------------------------------------------------
create table if not exists public.app_admins (
  user_id    uuid primary key references auth.users(id) on delete cascade,
  email      text not null,               -- only to read the table easily; the permission goes by user_id
  created_at timestamptz not null default now()
);
alter table public.app_admins enable row level security;
revoke all on public.app_admins from anon, authenticated;
grant select on public.app_admins to authenticated;
-- a user can ask only about himself: the app shows the tab when the answer has a row
drop policy if exists app_admins_select on public.app_admins;
create policy app_admins_select on public.app_admins for select to authenticated using (user_id = auth.uid());

do $$
begin
  insert into public.app_admins (user_id, email)
  select u.id, lower(u.email) from auth.users u where lower(u.email) = 'hag.swead@gmail.com'
  on conflict (user_id) do nothing;
  if not exists (select 1 from public.app_admins) then
    raise exception 'the manager has no user in Authentication -> Users';
  end if;
end $$;

create table if not exists public.admin_log (
  id        bigint generated always as identity primary key,
  at        timestamptz not null default now(),
  actor     text not null,
  action    text not null,
  ranch_id  uuid,                         -- no foreign key: the log stays when a farm is deleted
  farm_name text,
  details   jsonb not null default '{}'::jsonb
);
alter table public.admin_log enable row level security;
revoke all on public.admin_log from anon, authenticated;

alter table public.ranches       add column if not exists kind text check (kind in ('cattle', 'sheep'));   -- null: not known
alter table public.ranches       add column if not exists disabled_at timestamptz;                          -- not null: its users cannot log in
alter table public.ranch_members add column if not exists display_name text;

-- an owner and a coordinator may update the row of their farm (its name and its map), but not these columns
create or replace function public.guard_ranch_admin_columns() returns trigger
language plpgsql set search_path = public as $$
begin
  if current_user in ('authenticated', 'anon')
     and (new.kind is distinct from old.kind or new.disabled_at is distinct from old.disabled_at) then
    raise exception 'only the manager changes these columns' using errcode = '42501';
  end if;
  return new;
end $$;
drop trigger if exists ranches_guard_admin_columns on public.ranches;
create trigger ranches_guard_admin_columns before update on public.ranches
  for each row execute function public.guard_ranch_admin_columns();

-- ---------------------------------------------------------------------------------------------------------------------
-- 2. the functions. an error is a short code (member_elsewhere, last_owner ...), which the app turns into words
-- ---------------------------------------------------------------------------------------------------------------------

-- the e-mail of the manager; an error for anyone else
create or replace function public.admin_actor(p_actor uuid) returns text
language plpgsql stable security definer set search_path = public as $$
declare v_email text;
begin
  select a.email into v_email from public.app_admins a where a.user_id = p_actor;
  if v_email is null then raise exception 'not_admin'; end if;
  return v_email;
end $$;

create or replace function public.admin_write_log(p_actor uuid, p_action text, p_ranch uuid, p_details jsonb default '{}'::jsonb) returns void
language sql security definer set search_path = public as $$
  insert into public.admin_log (actor, action, ranch_id, farm_name, details)
  values (public.admin_actor(p_actor), p_action, p_ranch, (select r.name from public.ranches r where r.id = p_ranch), coalesce(p_details, '{}'::jsonb))
$$;

-- what is known about an e-mail: its login, the farm it is in, and whether it is a manager
create or replace function public.admin_find_user(p_actor uuid, p_email text) returns jsonb
language plpgsql stable security definer set search_path = public as $$
declare v_email text := lower(btrim(p_email));
begin
  perform public.admin_actor(p_actor);
  return jsonb_build_object(
    'user_id',   (select u.id from auth.users u where lower(u.email) = v_email limit 1),
    'farm_id',   (select m.ranch_id from public.ranch_members m where lower(m.user_email) = v_email order by m.created_at limit 1),
    'is_admin',  exists (select 1 from public.app_admins a join auth.users u on u.id = a.user_id where lower(u.email) = v_email));
end $$;

-- all the farms with their users and the number of the living animals in the herd
create or replace function public.admin_overview(p_actor uuid) returns jsonb
language plpgsql stable security definer set search_path = public as $$
begin
  perform public.admin_actor(p_actor);
  return (
    select coalesce(jsonb_agg(jsonb_build_object(
      'id', r.id, 'name', r.name, 'kind', r.kind, 'disabled_at', r.disabled_at, 'created_at', r.created_at,
      'animals', (select count(*) from public."CowDetails" c
                   where c.ranch_id = r.id and c.left_at is null and not coalesce(c.corpse, false)),
      'members', (select coalesce(jsonb_agg(jsonb_build_object(
                           'email', lower(m.user_email), 'name', m.display_name, 'role', m.role, 'has_login', u.id is not null,
                           'last_login', u.last_sign_in_at, 'is_admin', a.user_id is not null)
                         order by case m.role when 'owner' then 0 when 'coordinator' then 1 else 2 end, lower(m.user_email)), '[]'::jsonb)
                    from public.ranch_members m
                    left join auth.users u on lower(u.email) = lower(m.user_email)
                    left join public.app_admins a on a.user_id = u.id
                   where m.ranch_id = r.id)
    ) order by lower(r.name)), '[]'::jsonb)
    from public.ranches r);
end $$;

-- adds one user to a farm (used by the two functions after it)
create or replace function public.admin_put_member(p_ranch uuid, p_member jsonb) returns void
language plpgsql security definer set search_path = public as $$
declare
  v_email text := lower(btrim(p_member ->> 'email'));
  v_role  text := p_member ->> 'role';
  v_name  text := nullif(btrim(coalesce(p_member ->> 'name', '')), '');
begin
  if v_email is null or v_email !~ '^[^@[:space:]]+@[^@[:space:]]+\.[^@[:space:]]+$' then raise exception 'bad_email'; end if;
  if v_role is null or v_role not in ('owner', 'coordinator', 'cowboy') then raise exception 'bad_role'; end if;
  -- two saves of one e-mail at the same moment wait for each other
  perform pg_advisory_xact_lock(hashtext('member:' || v_email));
  if exists (select 1 from public.ranch_members m where lower(m.user_email) = v_email and m.ranch_id = p_ranch) then raise exception 'member_exists'; end if;
  if exists (select 1 from public.ranch_members m where lower(m.user_email) = v_email) then raise exception 'member_elsewhere'; end if;
  insert into public.ranch_members (ranch_id, user_email, role, display_name) values (p_ranch, v_email, v_role, v_name);
  -- the row that keeps the name of the farm and the map of a cowboy
  insert into public."UsersInfo" (email, name)
  select v_email, r.name from public.ranches r
   where r.id = p_ranch and not exists (select 1 from public."UsersInfo" i where lower(i.email) = v_email);
end $$;

create or replace function public.admin_create_farm(p_actor uuid, p_name text, p_kind text, p_members jsonb) returns uuid
language plpgsql security definer set search_path = public as $$
declare
  v_ranch uuid;
  v_owner text;
  v_item  jsonb;
begin
  perform public.admin_actor(p_actor);
  if nullif(btrim(coalesce(p_name, '')), '') is null then raise exception 'bad_name'; end if;
  if p_kind is null or p_kind not in ('cattle', 'sheep') then raise exception 'bad_kind'; end if;
  select lower(btrim(x ->> 'email')) into v_owner from jsonb_array_elements(p_members) x where x ->> 'role' = 'owner' limit 1;
  if v_owner is null then raise exception 'need_owner'; end if;

  insert into public.ranches (name, kind, legacy_email)
  values (btrim(p_name), p_kind, case when exists (select 1 from public.ranches r where r.legacy_email = v_owner) then null else v_owner end)
  returning id into v_ranch;
  for v_item in select x from jsonb_array_elements(p_members) x loop
    perform public.admin_put_member(v_ranch, v_item);
  end loop;
  perform public.admin_write_log(p_actor, 'farm_created', v_ranch, jsonb_build_object('kind', p_kind,
    'members', (select jsonb_agg(jsonb_build_object('email', m.user_email, 'role', m.role)) from public.ranch_members m where m.ranch_id = v_ranch)));
  return v_ranch;
end $$;

create or replace function public.admin_add_member(p_actor uuid, p_ranch uuid, p_member jsonb) returns void
language plpgsql security definer set search_path = public as $$
declare v_disabled timestamptz;
begin
  perform public.admin_actor(p_actor);
  select r.disabled_at into v_disabled from public.ranches r where r.id = p_ranch for update;
  if not found then raise exception 'no_farm'; end if;
  if v_disabled is not null then raise exception 'farm_disabled'; end if;
  perform public.admin_put_member(p_ranch, p_member);
  perform public.admin_write_log(p_actor, 'member_added', p_ranch, jsonb_build_object('email', lower(btrim(p_member ->> 'email')), 'role', p_member ->> 'role'));
end $$;

create or replace function public.admin_update_farm(p_actor uuid, p_ranch uuid, p_name text, p_kind text) returns void
language plpgsql security definer set search_path = public as $$
declare v_old public.ranches;
begin
  perform public.admin_actor(p_actor);
  if nullif(btrim(coalesce(p_name, '')), '') is null then raise exception 'bad_name'; end if;
  if p_kind is null or p_kind not in ('cattle', 'sheep') then raise exception 'bad_kind'; end if;
  select * into v_old from public.ranches r where r.id = p_ranch for update;
  if not found then raise exception 'no_farm'; end if;
  update public.ranches set name = btrim(p_name), kind = p_kind where id = p_ranch;
  -- the cowboys see the name from their own row: only where it is still the old name of the farm
  update public."UsersInfo" i set name = btrim(p_name)
   where i.name = v_old.name and lower(i.email) in (select lower(m.user_email) from public.ranch_members m where m.ranch_id = p_ranch);
  perform public.admin_write_log(p_actor, 'farm_changed', p_ranch,
    jsonb_build_object('old_name', v_old.name, 'name', btrim(p_name), 'old_kind', v_old.kind, 'kind', p_kind));
end $$;

-- the role of a user of the farm, checked before it is changed or removed: not of a manager, and a farm keeps an owner
create or replace function public.admin_check_member(p_actor uuid, p_ranch uuid, p_email text, p_new_role text) returns text
language plpgsql security definer set search_path = public as $$
declare v_role text;
begin
  perform public.admin_actor(p_actor);
  -- the changes of one farm wait for each other, so two of them cannot remove the last two owners
  perform 1 from public.ranches r where r.id = p_ranch for update;
  select m.role into v_role from public.ranch_members m where m.ranch_id = p_ranch and lower(m.user_email) = lower(btrim(p_email));
  if v_role is null then raise exception 'no_member'; end if;
  if (public.admin_find_user(p_actor, p_email) ->> 'is_admin')::boolean then raise exception 'is_admin'; end if;
  if v_role = 'owner' and p_new_role is distinct from 'owner'
     and (select count(*) from public.ranch_members m where m.ranch_id = p_ranch and m.role = 'owner') < 2 then
    raise exception 'last_owner';
  end if;
  return v_role;
end $$;

create or replace function public.admin_set_role(p_actor uuid, p_ranch uuid, p_email text, p_role text) returns void
language plpgsql security definer set search_path = public as $$
declare v_old text;
begin
  if p_role is null or p_role not in ('owner', 'coordinator', 'cowboy') then raise exception 'bad_role'; end if;
  v_old := public.admin_check_member(p_actor, p_ranch, p_email, p_role);
  update public.ranch_members set role = p_role where ranch_id = p_ranch and lower(user_email) = lower(btrim(p_email));
  perform public.admin_write_log(p_actor, 'role_changed', p_ranch, jsonb_build_object('email', lower(btrim(p_email)), 'old_role', v_old, 'role', p_role));
end $$;

-- the user leaves the farm; the animals and the records that he added stay in it
create or replace function public.admin_remove_member(p_actor uuid, p_ranch uuid, p_email text) returns void
language plpgsql security definer set search_path = public as $$
declare v_old text;
begin
  v_old := public.admin_check_member(p_actor, p_ranch, p_email, null);
  delete from public.ranch_members where ranch_id = p_ranch and lower(user_email) = lower(btrim(p_email));
  perform public.admin_write_log(p_actor, 'member_removed', p_ranch, jsonb_build_object('email', lower(btrim(p_email)), 'old_role', v_old));
end $$;

-- returns the logins of the farm: the Edge Function closes or opens them
create or replace function public.admin_set_disabled(p_actor uuid, p_ranch uuid, p_disabled boolean) returns jsonb
language plpgsql security definer set search_path = public as $$
begin
  perform public.admin_actor(p_actor);
  perform 1 from public.ranches r where r.id = p_ranch for update;
  if not found then raise exception 'no_farm'; end if;
  if p_disabled and exists (select 1 from public.ranch_members m join auth.users u on lower(u.email) = lower(m.user_email)
                            join public.app_admins a on a.user_id = u.id where m.ranch_id = p_ranch) then
    raise exception 'is_admin';
  end if;
  update public.ranches set disabled_at = case when p_disabled then coalesce(disabled_at, now()) end where id = p_ranch;
  perform public.admin_write_log(p_actor, case when p_disabled then 'farm_disabled' else 'farm_enabled' end, p_ranch);
  return (select coalesce(jsonb_agg(jsonb_build_object('user_id', u.id, 'email', lower(u.email))), '[]'::jsonb)
            from public.ranch_members m join auth.users u on lower(u.email) = lower(m.user_email) where m.ranch_id = p_ranch);
end $$;

-- the herd of a farm, to read only (a manager who helps a customer); every look is written in the log
create or replace function public.admin_herd(p_actor uuid, p_ranch uuid) returns jsonb
language plpgsql security definer set search_path = public as $$
begin
  perform public.admin_write_log(p_actor, 'herd_viewed', p_ranch);
  return (select coalesce(jsonb_agg(jsonb_build_object('id', c.id, 'number', c.number, 'type', c.cow_type, 'gender', c.gender, 'born', c.created_at,
                   'mother', c.number_mom, 'last_seen', c.last_seen_at, 'added_by', c.user_id) order by c.number, c.id), '[]'::jsonb)
            from public."CowDetails" c
           where c.ranch_id = p_ranch and c.left_at is null and not coalesce(c.corpse, false));
end $$;

create or replace function public.admin_read_log(p_actor uuid, p_ranch uuid default null) returns jsonb
language plpgsql stable security definer set search_path = public as $$
begin
  perform public.admin_actor(p_actor);
  return (select coalesce(jsonb_agg(to_jsonb(l) order by l.id desc), '[]'::jsonb)
            from (select * from public.admin_log g where p_ranch is null or g.ranch_id = p_ranch order by g.id desc limit 200) l);
end $$;

-- ---------------------------------------------------------------------------------------------------------------------
-- 3. only the server (service_role) calls the functions: Supabase gives every new function to everyone, so it is taken back
-- ---------------------------------------------------------------------------------------------------------------------
do $$
declare f record;
begin
  for f in select p.oid::regprocedure as name from pg_proc p join pg_namespace n on n.oid = p.pronamespace
            where n.nspname = 'public' and p.proname in ('admin_actor', 'admin_write_log', 'admin_find_user', 'admin_overview', 'admin_put_member',
              'admin_create_farm', 'admin_add_member', 'admin_update_farm', 'admin_check_member', 'admin_set_role', 'admin_remove_member',
              'admin_set_disabled', 'admin_herd', 'admin_read_log') loop
    execute format('revoke all on function %s from public, anon, authenticated', f.name);
    execute format('grant execute on function %s to service_role', f.name);
  end loop;
end $$;

commit;

notify pgrst, 'reload schema';

-- to check: one row, the manager
select email from public.app_admins;
