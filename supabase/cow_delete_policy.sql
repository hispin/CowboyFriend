-- Deleting an animal from the edit window of the app. The row of the animal is deleted from "CowDetails" (its events, calvings, links to treatments and tour
-- visits are deleted with it by the foreign keys, and the calves of a mother only lose their mom_id) and its picture is deleted from the storage.
-- The table needs a DELETE policy for the people of the ranch, and the storage needs the policy of cow_images_delete_policy.sql (run that one too).
-- Run this once in the Supabase SQL editor. Without it the app keeps the change as failed ("the server did not delete the cow").

drop policy if exists cowdetails_delete on public."CowDetails";
create policy cowdetails_delete on public."CowDetails" for delete to authenticated
  using (public.is_ranch_coordinator(ranch_id));
