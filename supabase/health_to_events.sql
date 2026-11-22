-- Moves the health problems of the animals to events (stage 3 of the events, see Event.kt and HealthEvents.kt in the app).
-- Run it once in the Supabase SQL editor, after herd_model.sql (or events.sql): it needs the table events.
-- It is safe to run again: an animal that has a medical problem or a pregnancy event already is skipped.
-- The app works also without it: an animal that has no events yet shows the problems of the column health_issues, and the first time its
-- problems are edited in the app they move to events by themselves. this script only does it for all the animals at once.
--
-- what is done: every code in the column "CowDetails".health_issues becomes one OPEN event of the animal, as if it was found today and
-- nobody treated it yet (so the list of the app looks the same after it):
--   "pregnant"                      -> a pregnancy event
--   every other code ("lameness", "calving", "weak_calf", "other:text" ...) -> a medical problem event, the code is kept as it is
-- the column health_issues is NOT changed or dropped: it stays as a copy of the problems (the app writes it when the events change),
-- because the view cow_status and the older versions of the app still read it.

insert into public.events (ranch_id, animal_id, type, status, opened_at, data, recorded_by)
select c.ranch_id,
       c.id,
       case when h.code = 'pregnant' then 'pregnancy' else 'medical_problem' end,
       'open',
       coalesce(c.updated_at, c.created_at, now()),
       case when h.code = 'pregnant' then '{}'::jsonb else jsonb_build_object('health_issue_code', h.code) end,
       -- the writer of the event is the owner of the animal, so he can close it from the app (a policy lets only the writer or a coordinator change it)
       coalesce(lower(c.user_id), 'migration')
from (
  select distinct c0.id, h0.code
  from public."CowDetails" c0
  cross join lateral jsonb_array_elements_text(coalesce(c0.health_issues, '[]'::jsonb)) as h0(code)
  where c0.ranch_id is not null
    and h0.code <> ''
    and not exists (
      select 1 from public.events e
      where e.animal_id = c0.id and e.type in ('medical_problem', 'pregnancy')
    )
) h
join public."CowDetails" c on c.id = h.id;

-- to check it (the number of events should be the number of problems of the animals that were moved):
--   select type, count(*) from public.events group by type;
--   select c.number, e.type, e.data->>'health_issue_code' as code, e.status
--     from public.events e join public."CowDetails" c on c.id = e.animal_id order by c.number;
-- to undo it (only the events that this script made, before anyone closed or added one: use the time you ran it):
--   delete from public.events where created_at >= '2026-11-16 12:00+00' and status = 'open' and type in ('medical_problem', 'pregnancy');
