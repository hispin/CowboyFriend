-- The stages of an animal (the document "טבלת המעברים"). Run it ONCE in the Supabase SQL editor, after tours_schema.sql. It is safe to run again: the
-- changes of the data are made only the first time (a mark is kept in the table migration_marks).
--
-- cow_type (the stage) is saved as a Hebrew text:  עגל, עגל רביה, עגלת גידול, מבכירה, פרה, פר, שור
--   * עגל         a calf that was not weaned
--   * עגל רביה    a male calf that was weaned and stayed in the herd
--   * עגלת גידול  a female that was weaned and stayed in the herd, up to the age of 3, not pregnant and not nursing
--   * מבכירה      a heifer (up to the age of 3) that is pregnant or nursing
--   * פרה         a female from the age of 3
--   * פר          a bull: a male with testicles that can mate
--   * שור         a steer: a castrated bull        (NOTE: "שור" used to mean a bull; the migration below makes those animals "פר")
-- the app moves the animals between the stages by itself (a weaning, a pregnancy, a calving, the age), and by the actions "make it a bull", "castration"
-- and "fix the status". the column has no check, so no change of the table is needed; this file moves the existing rows and teaches the summary of the
-- tour the new stages.

-- 1. the kind of a stage for the summary of the tour: a breeding calf counts as a calf, a heifer as a first-cow, a bull and a steer as bulls
create or replace function public.cow_kind(p_type text) returns text
language sql immutable as $$
  select case lower(btrim(coalesce(p_type, '')))
    when 'עגל'         then 'calf'      when 'calf'          then 'calf'
    when 'עגל רביה'    then 'calf'      when 'breeding calf' then 'calf'
    when 'מבכירה'      then 'first_cow' when 'first-cow'     then 'first_cow'
    when 'עגלת גידול'  then 'first_cow' when 'heifer'        then 'first_cow'
    when 'פרה'         then 'cow'       when 'cow'           then 'cow'
    when 'פר'          then 'bull'      when 'bull'          then 'bull'
    when 'שור'         then 'bull'      when 'steer'         then 'bull'
    else 'unknown'
  end
$$;

-- 2. a mark that says which changes of the data were already made (the changes below must not be made twice: after the first run a "שור" is a steer)
create table if not exists public.migration_marks (
  name       text primary key,
  made_at    timestamptz not null default now()
);
alter table public.migration_marks enable row level security;

do $$
begin
  if not exists (select 1 from public.migration_marks where name = 'cow_stages_v1') then
    -- every animal that was a "שור" (a bull) is a "פר"; the user marks the castrated ones by the action "castration"
    update public."CowDetails" set cow_type = 'פר' where cow_type = 'שור';

    -- the calves that were already weaned: a female is a heifer, a male is a breeding calf
    update public."CowDetails" set cow_type = 'עגלת גידול' where cow_type = 'עגל' and weaned_at is not null and gender = 'נקבה';
    update public."CowDetails" set cow_type = 'עגל רביה'   where cow_type = 'עגל' and weaned_at is not null and gender = 'זכר';

    insert into public.migration_marks (name) values ('cow_stages_v1');
  end if;
end
$$;

-- to check the result:
--   select cow_type, count(*) from public."CowDetails" group by cow_type order by 1;
