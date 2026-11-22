-- An animal that left the herd (sold, given away...): the day, and why. run this once in the SQL editor of Supabase.
-- the app does not show an animal that has left_at, but its row and its history stay in the table.
-- left_reason: 'sold', 'given' or 'other' (a death is not here: it is the event "death", the animal is a corpse)
alter table "CowDetails"
  add column if not exists left_at timestamptz,
  add column if not exists left_reason text;

-- the day a calf was weaned (also in herd_model.sql): a mother is "calving" while a living calf of hers is not weaned and has not left the herd
alter table "CowDetails"
  add column if not exists weaned_at timestamptz;
