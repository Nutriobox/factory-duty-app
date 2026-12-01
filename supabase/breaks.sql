-- ============================================================================
-- Washroom Break app: break-punch store + today's punches feed.
--
-- Break punches come from a DEDICATED washroom biometric machine (serial
-- ADZV221360768), kept completely separate from attendance/presence (which the
-- duty-allocation app reads, and which is fed from the SavvyHRMS sync). Every
-- punch on the washroom machine is a break punch (out → in), stored here.
--
-- Run this in the Supabase SQL editor (safe to re-run).
-- ============================================================================

-- Every punch from the washroom machine, de-duplicated by (biometric_id, punch_at).
create table if not exists break_punches (
    biometric_id text not null,
    punch_at     timestamptz not null,
    primary key (biometric_id, punch_at)
);
alter table break_punches enable row level security;

-- Record a washroom-machine punch. De-dupes; never touches presence/allocation.
-- Called by the biometric receiver for the washroom machine's serial only.
create or replace function record_break_punch(p_biometric_id text, p_punch_at timestamptz)
returns text
language plpgsql security definer set search_path = public as $$
begin
    insert into break_punches(biometric_id, punch_at)
    values (p_biometric_id, p_punch_at)
    on conflict do nothing;
    if not found then
        return 'duplicate';
    end if;
    return 'ok';
end;
$$;

-- Today's break punches (factory time, Asia/Kolkata) as local HH:MM:SS (second
-- precision so the monitor's countdown starts exactly at the punch), so the app
-- can pair them into breaks (out → in).
create or replace function today_punches()
returns table (biometric_id text, t text)
language sql
security definer
set search_path = public
as $$
  select
    p.biometric_id,
    to_char(p.punch_at at time zone 'Asia/Kolkata', 'HH24:MI:SS') as t
  from break_punches p
  where (p.punch_at at time zone 'Asia/Kolkata')::date
      = (now() at time zone 'Asia/Kolkata')::date
  order by p.biometric_id, p.punch_at;
$$;

-- Break punches on a specific factory day (Asia/Kolkata), for the report's date
-- filter / historical view. break_punches already persists every punch, so no
-- separate archive is needed.
create or replace function punches_on(p_date date)
returns table (biometric_id text, t text)
language sql
security definer
set search_path = public
as $$
  select
    p.biometric_id,
    to_char(p.punch_at at time zone 'Asia/Kolkata', 'HH24:MI:SS') as t
  from break_punches p
  where (p.punch_at at time zone 'Asia/Kolkata')::date = p_date
  order by p.biometric_id, p.punch_at;
$$;

grant execute on function record_break_punch(text, timestamptz) to anon, authenticated;
grant execute on function today_punches()                       to anon, authenticated;
grant execute on function punches_on(date)                      to anon, authenticated;
