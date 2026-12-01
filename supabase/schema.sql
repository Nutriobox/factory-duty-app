-- ============================================================================
-- Sukhna Ops — Supabase schema for users + per-app access.
-- Run this once in your Supabase project: Dashboard → SQL Editor → paste → Run.
-- ============================================================================

-- Password hashing (crypt / gen_salt).
create extension if not exists pgcrypto;

-- ----------------------------------------------------------------------------
-- Tables
-- ----------------------------------------------------------------------------
create table if not exists app_users (
    id            uuid primary key default gen_random_uuid(),
    username      text unique not null,
    display_name  text not null,
    password_hash text not null,
    is_active     boolean not null default true,
    created_at    timestamptz not null default now()
);

create table if not exists user_app_access (
    user_id  uuid not null references app_users(id) on delete cascade,
    app_key  text not null,              -- e.g. 'duty_allocation'
    primary key (user_id, app_key)
);

-- ----------------------------------------------------------------------------
-- Lock the tables down. RLS is on and there are NO policies for the anon role,
-- so the app's anon key can't read password hashes or the user list directly.
-- Only the login function below (SECURITY DEFINER) can read them.
-- ----------------------------------------------------------------------------
alter table app_users       enable row level security;
alter table user_app_access enable row level security;

-- ----------------------------------------------------------------------------
-- Login function: verifies the password server-side and returns the user plus
-- their allowed app keys. Returns no rows on a bad username/password.
-- ----------------------------------------------------------------------------
create or replace function app_login(p_username text, p_password text)
returns table(username text, display_name text, app_keys text[])
language sql
security definer
-- `extensions` is where Supabase installs pgcrypto (crypt / gen_salt).
set search_path = public, extensions
as $$
    select u.username,
           u.display_name,
           coalesce(
               array_agg(a.app_key) filter (where a.app_key is not null),
               '{}'
           ) as app_keys
    from app_users u
    left join user_app_access a on a.user_id = u.id
    where u.username = lower(p_username)
      and u.is_active
      and u.password_hash = crypt(p_password, u.password_hash)
    group by u.username, u.display_name;
$$;

-- The app calls this with the anon key; nothing else is reachable.
revoke all on function app_login(text, text) from public;
grant execute on function app_login(text, text) to anon, authenticated;

-- ----------------------------------------------------------------------------
-- Helper to create/update a user with a plaintext password (hashed here).
--   select set_app_user('ramesh', 'Ramesh Kumar', 'somePassword', array['duty_allocation']);
-- ----------------------------------------------------------------------------
create or replace function set_app_user(
    p_username text,
    p_display_name text,
    p_password text,
    p_app_keys text[]
)
returns void
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
    v_id uuid;
begin
    insert into app_users (username, display_name, password_hash)
    values (lower(p_username), p_display_name, crypt(p_password, gen_salt('bf')))
    on conflict (username) do update
        set display_name = excluded.display_name,
            password_hash = excluded.password_hash,
            is_active = true
    returning id into v_id;

    delete from user_app_access where user_id = v_id;
    if p_app_keys is not null then
        insert into user_app_access (user_id, app_key)
        select v_id, unnest(p_app_keys)
        on conflict do nothing;
    end if;
end;
$$;

-- ----------------------------------------------------------------------------
-- Seed the two starter accounts (change the passwords).
-- ----------------------------------------------------------------------------
select set_app_user('admin',      'Administrator',   'sukhna@admin1', array['duty_allocation']);
select set_app_user('supervisor', 'Line Supervisor', 'sukhna@sup1',   array['duty_allocation']);

-- To add more later, just run set_app_user(...) again — no app change needed.
