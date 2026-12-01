-- ============================================================================
-- Sukhna Ops — in-app user administration.
-- Run AFTER schema.sql and data.sql. Safe to re-run.
--
-- An admin is simply a user who has the 'user_admin' app key. Admin actions
-- require a session TOKEN (issued at login) that belongs to such a user, so
-- only someone signed in as an admin can create/change users — even though the
-- app's anon key is public.
-- ============================================================================

-- Session tokens issued at login.
create table if not exists sessions (
    token      uuid primary key default gen_random_uuid(),
    user_id    uuid not null references app_users(id) on delete cascade,
    created_at timestamptz not null default now()
);
alter table sessions enable row level security;

-- app_login now also returns a session token (return type changed → drop first).
drop function if exists app_login(text, text);
create function app_login(p_username text, p_password text)
returns table(username text, display_name text, app_keys text[], token uuid)
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
    v_user  app_users;
    v_token uuid;
begin
    select * into v_user
    from app_users u
    where u.username = lower(p_username)
      and u.is_active
      and u.password_hash = crypt(p_password, u.password_hash);

    if not found then
        return;  -- invalid credentials → no rows
    end if;

    insert into sessions(user_id) values (v_user.id) returning sessions.token into v_token;

    return query
        select v_user.username,
               v_user.display_name,
               coalesce(array_agg(a.app_key) filter (where a.app_key is not null), '{}'),
               v_token
        from user_app_access a
        where a.user_id = v_user.id;
end;
$$;
grant execute on function app_login(text, text) to anon, authenticated;

-- True when the token belongs to a user with 'user_admin' access.
create or replace function app_is_admin(p_token uuid)
returns boolean
language sql security definer set search_path = public as $$
    select exists(
        select 1
        from sessions s
        join user_app_access a on a.user_id = s.user_id
        where s.token = p_token and a.app_key = 'user_admin'
    );
$$;

-- List all users (admin only).
create or replace function admin_list_users(p_token uuid)
returns table(username text, display_name text, app_keys text[])
language plpgsql security definer set search_path = public as $$
begin
    if not app_is_admin(p_token) then raise exception 'not authorized'; end if;
    return query
        select u.username,
               u.display_name,
               coalesce(array_agg(a.app_key) filter (where a.app_key is not null), '{}')
        from app_users u
        left join user_app_access a on a.user_id = u.id
        group by u.username, u.display_name
        order by u.display_name;
end;
$$;

-- Create or update a user (admin only). Empty password keeps the existing one.
create or replace function admin_set_user(
    p_token uuid, p_username text, p_display_name text, p_password text, p_app_keys text[]
)
returns void
language plpgsql security definer set search_path = public, extensions as $$
declare v_id uuid;
begin
    if not app_is_admin(p_token) then raise exception 'not authorized'; end if;

    insert into app_users(username, display_name, password_hash)
    values (lower(p_username), p_display_name,
            crypt(case when p_password = '' then gen_random_uuid()::text else p_password end, gen_salt('bf')))
    on conflict (username) do update
        set display_name = excluded.display_name,
            password_hash = case when p_password = '' then app_users.password_hash else excluded.password_hash end,
            is_active = true
    returning id into v_id;

    delete from user_app_access where user_id = v_id;
    if p_app_keys is not null then
        insert into user_app_access(user_id, app_key)
        select v_id, unnest(p_app_keys) on conflict do nothing;
    end if;
end;
$$;

-- Delete a user (admin only).
create or replace function admin_delete_user(p_token uuid, p_username text)
returns void
language plpgsql security definer set search_path = public as $$
begin
    if not app_is_admin(p_token) then raise exception 'not authorized'; end if;
    delete from app_users where username = lower(p_username);
end;
$$;

grant execute on function app_is_admin(uuid)                              to anon, authenticated;
grant execute on function admin_list_users(uuid)                         to anon, authenticated;
grant execute on function admin_set_user(uuid, text, text, text, text[]) to anon, authenticated;
grant execute on function admin_delete_user(uuid, text)                  to anon, authenticated;

-- ----------------------------------------------------------------------------
-- Bootstrap the admin account: Mayank (change the password later from the app).
-- 'user_admin' gives the User Management tile; 'duty_allocation' gives that app.
-- ----------------------------------------------------------------------------
select set_app_user('mayank', 'Mayank', '1234', array['duty_allocation', 'user_admin']);
