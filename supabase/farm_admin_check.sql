-- Checks farm_admin.sql on the server itself, and saves nothing: the whole check ends with an error on purpose, which takes everything back.
-- Run it in the Supabase SQL editor after farm_admin.sql. The message to look for:  ALL THE CHECKS PASSED - nothing was saved
-- Any other message is a problem: copy it.

do $$
declare
  v_admin uuid;
  v_farm  uuid;
  v_row   jsonb;
  v_code  text;
  f       record;
begin
  select user_id into v_admin from public.app_admins limit 1;
  if v_admin is null then raise exception 'PROBLEM: no manager in app_admins'; end if;

  -- a farm with its users
  v_farm := public.admin_create_farm(v_admin, ' check farm ', 'sheep',
    '[{"email":"Check-Owner@example.invalid","role":"owner","name":"A"},{"email":"check-cowboy@example.invalid","role":"cowboy"}]');
  select x into v_row from jsonb_array_elements(public.admin_overview(v_admin)) x where x ->> 'id' = v_farm::text;
  if v_row is null or v_row ->> 'name' <> 'check farm' or v_row ->> 'kind' <> 'sheep' or jsonb_array_length(v_row -> 'members') <> 2
     or v_row -> 'members' -> 0 ->> 'email' <> 'check-owner@example.invalid' or (v_row ->> 'animals')::int <> 0 then
    raise exception 'PROBLEM: the new farm is not as it was written: %', v_row;
  end if;

  -- what has to be refused, each with its code
  for f in select * from (values
      ('not_admin',        format('select public.admin_overview(%L)', gen_random_uuid())),
      ('need_owner',       format('select public.admin_create_farm(%L, ''x'', ''cattle'', ''[{"email":"a@b.co","role":"cowboy"}]'')', v_admin)),
      ('bad_name',         format('select public.admin_create_farm(%L, '' '', ''cattle'', ''[]'')', v_admin)),
      ('bad_email',        format('select public.admin_add_member(%L, %L, ''{"email":"no mail","role":"cowboy"}'')', v_admin, v_farm)),
      ('bad_role',         format('select public.admin_add_member(%L, %L, ''{"email":"a@example.invalid","role":"king"}'')', v_admin, v_farm)),
      ('member_exists',    format('select public.admin_add_member(%L, %L, ''{"email":"check-cowboy@example.invalid","role":"cowboy"}'')', v_admin, v_farm)),
      ('member_elsewhere', format('select public.admin_create_farm(%L, ''x'', ''cattle'', ''[{"email":"check-owner@example.invalid","role":"owner"}]'')', v_admin)),
      ('last_owner',       format('select public.admin_remove_member(%L, %L, ''check-owner@example.invalid'')', v_admin, v_farm)),
      ('last_owner',       format('select public.admin_set_role(%L, %L, ''check-owner@example.invalid'', ''cowboy'')', v_admin, v_farm)),
      ('no_member',        format('select public.admin_remove_member(%L, %L, ''nobody@example.invalid'')', v_admin, v_farm))
    ) t(code, call) loop
    v_code := 'nothing was refused';
    begin
      execute f.call;
    exception when others then
      v_code := sqlerrm;
    end;
    if v_code <> f.code then raise exception 'PROBLEM: expected %, got: % (%)', f.code, v_code, f.call; end if;
  end loop;

  -- the changes
  perform public.admin_set_role(v_admin, v_farm, 'check-cowboy@example.invalid', 'owner');
  perform public.admin_remove_member(v_admin, v_farm, 'check-owner@example.invalid');
  perform public.admin_add_member(v_admin, v_farm, '{"email":"check-two@example.invalid","role":"coordinator","name":"B"}');
  perform public.admin_update_farm(v_admin, v_farm, 'check farm 2', 'cattle');
  perform public.admin_set_disabled(v_admin, v_farm, true);
  if (select disabled_at is null or name <> 'check farm 2' or kind <> 'cattle' from public.ranches where id = v_farm) then
    raise exception 'PROBLEM: the farm was not changed';
  end if;
  if (select count(*) from public."UsersInfo" where name = 'check farm 2') < 2 then raise exception 'PROBLEM: the name was not changed for the users'; end if;
  perform public.admin_set_disabled(v_admin, v_farm, false);
  perform public.admin_herd(v_admin, v_farm);
  if jsonb_array_length(public.admin_read_log(v_admin, v_farm)) <> 8 then
    raise exception 'PROBLEM: the log has % rows and not 8', jsonb_array_length(public.admin_read_log(v_admin, v_farm));
  end if;

  -- a user of an app cannot call the functions or write the managers
  if has_function_privilege('authenticated', 'public.admin_overview(uuid)', 'execute')
     or has_function_privilege('anon', 'public.admin_create_farm(uuid,text,text,jsonb)', 'execute')
     or has_table_privilege('authenticated', 'public.app_admins', 'insert')
     or has_table_privilege('authenticated', 'public.admin_log', 'select') then
    raise exception 'PROBLEM: a user of the app has a permission that only the server should have';
  end if;

  raise exception 'ALL THE CHECKS PASSED - nothing was saved';
end $$;
