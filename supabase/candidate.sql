-- the female calves that the farmer chose as replacement heifers (true / false; null: never chosen). run this once in the SQL editor of Supabase.
-- until it runs, the choice stays on the phone that made it and waits there to be sent.
alter table "CowDetails"
  add column if not exists candidate boolean;
