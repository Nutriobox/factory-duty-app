-- ============================================================================
-- Duty-line allocations are for ONE shift/day, driven by the biometric data.
--
-- WHY: allocation-persist.sql stopped apply_punch from clearing allocations on
-- punch-out (to protect workers on breaks, back when breaks went through the
-- gate machine) and relied on a nightly reset that was never set up — so an
-- allocation made days ago still showed as "allocated". Breaks now use the
-- separate washroom machine (record_break_punch), so a GATE punch-out really
-- means the worker left the factory, i.e. their shift ended.
--
-- CHANGES:
--   1. apply_punch: a gate punch-out clears the worker's allocation again.
--   2. list_current_allocations: only allocations made TODAY (factory time)
--      count — a safety net so nothing carries over to the next day even if a
--      punch-out is missed.
--   3. One-time cleanup of any allocation older than today.
--
-- Run this in the Supabase SQL editor (safe to re-run).
-- ============================================================================

-- 1. Gate punch toggles presence; punch-OUT (left the factory) clears allocation.
create or replace function apply_punch(p_biometric_id text, p_punch_at timestamptz)
returns text
language plpgsql security definer set search_path = public as $$
begin
    insert into punch_events(biometric_id, punch_at)
    values (p_biometric_id, p_punch_at)
    on conflict do nothing;
    if not found then
        return 'duplicate';
    end if;

    if exists (select 1 from presence where biometric_id = p_biometric_id) then
        delete from presence    where biometric_id = p_biometric_id;   -- shift over
        delete from allocations where biometric_id = p_biometric_id;   -- off duty
        return 'out';
    else
        insert into presence(biometric_id) values (p_biometric_id);
        return 'in';
    end if;
end;
$$;

-- 2. Only today's allocations are "current".
create or replace function list_current_allocations()
returns table(biometric_id text, duty_line text)
language sql security definer set search_path = public as $$
    select biometric_id, duty_line
    from allocations
    where (allocated_at at time zone 'Asia/Kolkata')::date
        = (now()        at time zone 'Asia/Kolkata')::date;
$$;

-- 3. Clear out anything left over from previous days right now.
delete from allocations
where (allocated_at at time zone 'Asia/Kolkata')::date
    < (now()        at time zone 'Asia/Kolkata')::date;

grant execute on function apply_punch(text, timestamptz)  to anon, authenticated;
grant execute on function list_current_allocations()      to anon, authenticated;
