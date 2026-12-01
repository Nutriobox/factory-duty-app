-- ============================================================================
-- Per-user app access: "Employees" is now its own app key.
--
-- Until now the Employees tile was tied to the admin key ('user_admin'), so it
-- couldn't be granted on its own. The app now uses a separate 'employees' key
-- (and the User Management screen has an "Employees" switch for it).
--
-- Upgrade safety: every existing admin keeps the Employees tile they had.
-- Run once in the Supabase SQL editor (safe to re-run).
--
-- App keys in use:  duty_allocation | washroom_break | employees | user_admin
-- ============================================================================
insert into user_app_access (user_id, app_key)
select user_id, 'employees'
from user_app_access
where app_key = 'user_admin'
on conflict do nothing;
