-- The breed of an animal (the sheep app asks for it when an animal is added; the cattle app does not use it yet).
-- Run it once in the Supabase SQL editor. Running it again changes nothing.
-- Until it is run, the app still saves the animal: the breed is sent by a separate update after the row (see CowExtras and SyncEngine), and its failure is
-- only logged, so the breed stays on the phone only.
--
-- breed: the Hebrew name, as the app saves it (the array breed_stored of the app), e.g. 'דורפר'; null when it is not known

alter table public."CowDetails"
  add column if not exists breed text;
