-- ============================================================================
-- Shared break schedule: lets the Sukhna Ops phone app edit break timings and
-- have the washroom Break Monitor pick them up. One row per shift; the schedule
-- is stored as JSON: { "windows": [ { type, start, end, allocatedMins, batched } ],
--                      "washroom": { perBreakMins, count } }.
--
-- Run this in the Supabase SQL editor (safe to re-run).
-- ============================================================================

create table if not exists break_schedules (
    shift      text primary key,          -- 'SHIFT_1' | 'SHIFT_2' | 'SHIFT_3'
    data       jsonb not null,
    updated_at timestamptz not null default now()
);
alter table break_schedules enable row level security;

-- Read one shift's schedule (returns null if never saved).
create or replace function get_break_schedule(p_shift text)
returns jsonb
language sql security definer set search_path = public as $$
    select data from break_schedules where shift = p_shift;
$$;

-- Upsert one shift's schedule.
create or replace function set_break_schedule(p_shift text, p_data jsonb)
returns void
language plpgsql security definer set search_path = public as $$
begin
    insert into break_schedules(shift, data, updated_at)
    values (p_shift, p_data, now())
    on conflict (shift) do update set data = excluded.data, updated_at = now();
end;
$$;

grant execute on function get_break_schedule(text)        to anon, authenticated;
grant execute on function set_break_schedule(text, jsonb) to anon, authenticated;
