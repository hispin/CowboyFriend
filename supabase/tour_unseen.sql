-- Patch: "seen today" that is taken back during a tour no longer counts as seen in that tour. Run it once in the Supabase SQL editor, after
-- tours_schema.sql. It replaces the function cow_log_visit (the trigger stays as it is); running it again changes nothing. The same function is in
-- tours_schema.sql, so running that file again keeps the fix.
--
-- The problem: every change of last_seen_at marked the visit of the tour as "seen", also the change that takes a sighting back (the phone writes the
-- earlier day, or none), and the mark was never removed. So the tour history showed animals that the summary on the phone did not.
-- Now: a day that goes back (an earlier day, or none) removes the mark of this tour; a later day sets it. The times of the phone are only compared
-- with each other, so a phone clock that differs from the server does not matter.
-- Tours that are closed already keep the summary they were saved with.

create or replace function public.cow_log_visit() returns trigger
language plpgsql as $$
declare
  v_tour    uuid;
  v_new     jsonb := to_jsonb(new);
  v_old     jsonb;
  v_changes jsonb := '{}'::jsonb;
  v_seen    boolean := false;
  v_unseen  boolean := false;
  k         text;
  -- the fields that count as a change of the cow (updated_at / updated_by are not)
  v_tracked text[] := array['number', 'number_mom', 'gender', 'cow_type', 'comment', 'latitude', 'longitude',
                            'corpse', 'last_seen_at', 'with_mom', 'marked_tag', 'num_of_calvings', 'health_issues'];
begin
  select t.id into v_tour
    from public.tours t
   where t.ranch_id = new.ranch_id and t.started_by = public.auth_email() and t.status = 'open'
   limit 1;
  if v_tour is null then return null; end if;

  if tg_op = 'INSERT' then
    v_changes := jsonb_build_object('created', true);
    v_seen := true;
  else
    v_old := to_jsonb(old);
    foreach k in array v_tracked loop
      if v_old -> k is distinct from v_new -> k then
        v_changes := v_changes || jsonb_build_object(k, jsonb_build_array(v_old -> k, v_new -> k));
      end if;
    end loop;
    if v_changes = '{}'::jsonb then return null; end if;      -- nothing that matters changed
    v_seen := v_changes ? 'last_seen_at';
    -- "seen today" was taken back: the day goes back to an earlier one, or to none
    if v_seen and (new.last_seen_at is null or new.last_seen_at < old.last_seen_at) then
      v_seen := false;
      v_unseen := true;
    end if;
  end if;

  insert into public.cow_visits as cv
    (ranch_id, tour_id, cow_id, cow_number, seen, cow_type, corpse, with_mom, marked_tag, latitude, longitude, comment, changes)
  values
    (new.ranch_id, v_tour, new.id, new.number, v_seen, new.cow_type, coalesce(new.corpse, false),
     coalesce(new.with_mom = new.last_seen_at, false), coalesce(new.marked_tag, false),
     new.latitude, new.longitude, new.comment, v_changes)
  on conflict (tour_id, cow_id) do update set
    cow_number = excluded.cow_number,
    last_at    = now(),
    seen       = case when v_unseen then false else cv.seen or excluded.seen end,
    cow_type   = excluded.cow_type,
    corpse     = excluded.corpse,
    with_mom   = excluded.with_mom,
    marked_tag = excluded.marked_tag,
    latitude   = excluded.latitude,
    longitude  = excluded.longitude,
    comment    = excluded.comment,
    changes    = public.merge_changes(cv.changes, excluded.changes);
  return null;
end
$$;
