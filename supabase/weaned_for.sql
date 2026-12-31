-- what a weaned young one is for, when it stays a calf / a lamb in the herd: 'sale' or 'fattening' (null: it is raised, and moves on by its sex).
-- run this once in the SQL editor of Supabase. until it runs, the choice stays on the phone that made it and waits there to be sent.
alter table "CowDetails"
  add column if not exists weaned_for text;
