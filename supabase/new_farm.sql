-- A new farm for a new user, for example the sheep flock of the sheep app. Every farm sees only its own animals (row level security by ranch), so
-- the user of a sheep farm does not see the cattle of another farm. Both apps use the same server and the same tables.
--
-- before running:
--   1. make the user in Supabase: Authentication -> Users -> Add user (the e-mail and a password; the app signs in with them)
--   2. write the e-mail and the name of the farm in the two lines below
-- Run it in the Supabase SQL editor, after tours_schema.sql. It is safe to run again: what exists is not made twice.
--
-- do not use the e-mail of a farm that exists: one e-mail sees one farm in the app (the first one), so the sheep app would show its cattle.

do $$
declare
  v_email text := lower('WRITE-THE-EMAIL-HERE');
  v_farm  text := 'WRITE-THE-NAME-OF-THE-FARM-HERE';
  v_ranch uuid;
begin
  if v_email like 'write-%' or v_farm like 'WRITE-%' then
    raise exception 'write the e-mail and the name of the farm at the top of the script';
  end if;
  -- a farm without a user would look done, and the sign in of the app would fail: the user is made first (step 1)
  if not exists (select 1 from auth.users u where lower(u.email) = v_email) then
    raise exception 'there is no user with the e-mail % yet: make it in Authentication -> Users, and run this again', v_email;
  end if;
  if exists (select 1 from public.ranch_members m
             join public.ranches r on r.id = m.ranch_id
             where lower(m.user_email) = v_email and coalesce(r.legacy_email, '') <> v_email) then
    raise exception '% is already a member of another farm', v_email;
  end if;

  insert into public.ranches (name, legacy_email) values (v_farm, v_email)
  on conflict (legacy_email) do nothing;
  select id into v_ranch from public.ranches where legacy_email = v_email;

  insert into public.ranch_members (ranch_id, user_email, role) values (v_ranch, v_email, 'owner')
  on conflict do nothing;

  -- the name that the app shows at the top, and the row that keeps the gates and the other items of the map
  insert into public."UsersInfo" (email, name)
  select v_email, v_farm
  where not exists (select 1 from public."UsersInfo" u where lower(u.email) = v_email);
end $$;

-- to check (one row is expected, with the new farm):
--   select r.name, m.user_email, m.role from public.ranch_members m join public.ranches r on r.id = m.ranch_id order by r.created_at desc limit 3;
