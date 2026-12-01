-- ============================================================================
-- Live app-access refresh (no re-login needed).
--
-- The phone app caches a user's allowed apps at login. This RPC lets the app
-- re-read the CURRENT access for a signed-in session token, so changes made in
-- User Management take effect within seconds instead of only after log out/in.
--
-- Returns no rows if the token is unknown or the user was deleted/deactivated —
-- the app treats that as "sign out".
--
-- Run once in the Supabase SQL editor (project lfclpcjqkwsxfeqfthzh). Safe to re-run.
-- ============================================================================
create or replace function app_session(p_token uuid)
returns table(username text, display_name text, app_keys text[])
language sql
security definer
set search_path = public
as $$
    select u.username,
           u.display_name,
           coalesce(array_agg(a.app_key) filter (where a.app_key is not null), '{}')
    from sessions s
    join app_users u on u.id = s.user_id
    left join user_app_access a on a.user_id = u.id
    where s.token = p_token
      and u.is_active
    group by u.username, u.display_name;
$$;

grant execute on function app_session(uuid) to anon, authenticated;
