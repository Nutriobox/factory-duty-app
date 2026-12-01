-- ============================================================================
-- Sukhna Ops — Supabase schema for allocations + attendance (biometric).
-- Run AFTER schema.sql: Dashboard → SQL Editor → paste → Run. Safe to re-run.
-- ============================================================================

-- ----------------------------------------------------------------------------
-- Duty-line allocations. One row per worker per duty day; the primary key makes
-- a worker hold at most one line per day.
-- ----------------------------------------------------------------------------
create table if not exists allocations (
    date_key     text not null,            -- duty day, e.g. '2026-10-28'
    employee_id  text not null,            -- HRMS employee code
    duty_line    text not null,            -- DutyLine enum name, e.g. 'MOMO'
    allocated_by text,
    allocated_at timestamptz not null default now(),
    primary key (date_key, employee_id)
);
alter table allocations enable row level security;  -- reached only via the RPCs below

create or replace function list_allocations(p_date_key text)
returns table(employee_id text, duty_line text)
language sql security definer set search_path = public as $$
    select employee_id, duty_line from allocations where date_key = p_date_key;
$$;

-- Assign or re-assign a worker's duty line for the day (last write wins).
create or replace function allocate_duty(
    p_date_key text, p_employee_id text, p_duty_line text, p_by text default null
)
returns void
language sql security definer set search_path = public as $$
    insert into allocations(date_key, employee_id, duty_line, allocated_by)
    values (p_date_key, p_employee_id, p_duty_line, p_by)
    on conflict (date_key, employee_id)
    do update set duty_line = excluded.duty_line,
                  allocated_by = excluded.allocated_by,
                  allocated_at = now();
$$;

create or replace function unallocate_duty(p_date_key text, p_employee_id text)
returns void
language sql security definer set search_path = public as $$
    delete from allocations where date_key = p_date_key and employee_id = p_employee_id;
$$;

grant execute on function list_allocations(text)               to anon, authenticated;
grant execute on function allocate_duty(text, text, text, text) to anon, authenticated;
grant execute on function unallocate_duty(text, text)          to anon, authenticated;

-- ----------------------------------------------------------------------------
-- Biometric attendance. The machine (via its cloud-server push) records a punch
-- per present worker per day, keyed by biometric id. The app reads who's present.
-- ----------------------------------------------------------------------------
create table if not exists biometric_punches (
    biometric_id text not null,
    date_key     text not null,            -- duty day the punch belongs to
    punch_at     timestamptz not null default now(),
    primary key (biometric_id, date_key)
);
alter table biometric_punches enable row level security;

create or replace function present_biometric_ids(p_date_key text)
returns table(biometric_id text)
language sql security definer set search_path = public as $$
    select distinct biometric_id from biometric_punches where date_key = p_date_key;
$$;

-- Called by the device→Supabase bridge (Edge Function) when a punch arrives.
create or replace function record_punch(p_biometric_id text, p_date_key text)
returns void
language sql security definer set search_path = public as $$
    insert into biometric_punches(biometric_id, date_key)
    values (p_biometric_id, p_date_key)
    on conflict do nothing;
$$;

grant execute on function present_biometric_ids(text) to anon, authenticated;
grant execute on function record_punch(text, text)    to anon, authenticated;

-- Seed a few punches to test the present-today flow before the machine is live:
--   select record_punch('FCTLSV25', to_char(now(),'YYYY-MM-DD'));
