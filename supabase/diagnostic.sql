-- ============================================================================
-- Diagnostic: did the biometric machine push ANY punches, and when?
-- Read-only. Safe to run anytime. Paste into Supabase → SQL Editor → Run.
-- ============================================================================

-- How many punches have EVER been recorded, and the most recent time.
create or replace function punch_summary()
returns table(total bigint, today bigint, last_punch timestamptz, last_id text)
language sql security definer set search_path = public as $$
    select
        (select count(*) from punch_events),
        (select count(*) from punch_events
            where punch_at >= (now() at time zone 'Asia/Kolkata')::date),
        (select max(punch_at) from punch_events),
        (select biometric_id from punch_events order by punch_at desc limit 1);
$$;

-- The last 20 raw punches exactly as the machine sent them (PIN + time).
create or replace function recent_punches()
returns table(biometric_id text, punch_at timestamptz)
language sql security definer set search_path = public as $$
    select biometric_id, punch_at from punch_events order by punch_at desc limit 20;
$$;

grant execute on function punch_summary() to anon, authenticated;
grant execute on function recent_punches() to anon, authenticated;
