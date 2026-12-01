-- ============================================================================
-- Outlet staff NAMES, pulled from the eSSL device's enrolled user list.
--
-- The bridge reads each outlet device's user records (PIN + Name) and stores them
-- here, so the Outlet Attendance screen shows real names instead of biometric IDs.
-- (Outlet user data no longer leaks into the factory washroom sync.)
--
-- Run once in the Supabase SQL editor (project lfclpcjqkwsxfeqfthzh). Safe to re-run.
-- ============================================================================
create table if not exists outlet_employees (
    biometric_id text primary key,
    name         text not null,
    serial       text,
    updated_at   timestamptz not null default now()
);
alter table outlet_employees enable row level security;

create or replace function record_outlet_user(p_serial text, p_biometric_id text, p_name text)
returns void
language sql security definer set search_path = public as $$
    insert into outlet_employees(biometric_id, name, serial, updated_at)
    values (p_biometric_id, p_name, p_serial, now())
    on conflict (biometric_id) do update
        set name = excluded.name, serial = excluded.serial, updated_at = now();
$$;

create or replace function list_outlet_employees()
returns table(biometric_id text, name text)
language sql security definer set search_path = public as $$
    select biometric_id, name from outlet_employees;
$$;

grant execute on function record_outlet_user(text, text, text) to anon, authenticated;
grant execute on function list_outlet_employees()             to anon, authenticated;
