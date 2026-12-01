-- ============================================================================
-- "Remove from break" (phone app, Live tab).
--
-- A supervisor can end one or more workers' ongoing break from the phone. The
-- break is CLOSED at the current time (so it's a completed break in the report)
-- but tagged system_closed = true so it shows as "completed through system"
-- rather than a normal punch-out.
--
-- Run this in the Supabase SQL editor (safe to re-run).
-- ============================================================================

-- Tag the punch that closed a break through the system.
alter table break_punches
    add column if not exists system_closed boolean not null default false;

-- Close the current ongoing break for each given worker by inserting a return
-- punch flagged system_closed. A worker is "on break" when their count of KEPT
-- punches today is odd. "Kept" mirrors the app's BreakDeriver exactly: punches
-- within 30s of the previous kept punch are mispunches and ignored — so a worker
-- can be on break with an even RAW count. (The old version counted raw punches
-- and silently skipped such workers, so Remove did nothing for them.)
--
-- The closing punch is placed at least 31s after the open punch so the app's own
-- 30s debounce keeps it (otherwise it'd be dropped and the break stay open).
-- Workers not on break are skipped. Returns how many breaks were closed.
create or replace function close_breaks_system(p_ids text[])
returns int
language plpgsql
security definer
set search_path = public
as $$
declare
    v_id        text;
    r           record;
    last_kept   timestamptz;
    kept        int;
    v_closed    int := 0;
    v_insert    timestamptz;
begin
    foreach v_id in array coalesce(p_ids, array[]::text[]) loop
        last_kept := null;
        kept := 0;
        for r in
            select punch_at
            from break_punches
            where biometric_id = v_id
              and (punch_at at time zone 'Asia/Kolkata')::date
                  = (now() at time zone 'Asia/Kolkata')::date
            order by punch_at
        loop
            if last_kept is null or extract(epoch from (r.punch_at - last_kept)) >= 30 then
                kept := kept + 1;
                last_kept := r.punch_at;
            end if;
        end loop;

        if kept % 2 = 1 then
            v_insert := greatest(now(), last_kept + interval '31 seconds');
            insert into break_punches(biometric_id, punch_at, system_closed)
            values (v_id, v_insert, true)
            on conflict do nothing;
            v_closed := v_closed + 1;
        end if;
    end loop;
    return v_closed;
end;
$$;

-- today_punches / punches_on now also return the system_closed flag as `sys`
-- (extra column; existing callers that read only biometric_id + t are unaffected).
-- Return type changes, so drop first.
drop function if exists today_punches();
create function today_punches()
returns table (biometric_id text, t text, sys boolean)
language sql
security definer
set search_path = public
as $$
  select
    p.biometric_id,
    to_char(p.punch_at at time zone 'Asia/Kolkata', 'HH24:MI:SS') as t,
    p.system_closed as sys
  from break_punches p
  where (p.punch_at at time zone 'Asia/Kolkata')::date
      = (now() at time zone 'Asia/Kolkata')::date
  order by p.biometric_id, p.punch_at;
$$;

drop function if exists punches_on(date);
create function punches_on(p_date date)
returns table (biometric_id text, t text, sys boolean)
language sql
security definer
set search_path = public
as $$
  select
    p.biometric_id,
    to_char(p.punch_at at time zone 'Asia/Kolkata', 'HH24:MI:SS') as t,
    p.system_closed as sys
  from break_punches p
  where (p.punch_at at time zone 'Asia/Kolkata')::date = p_date
  order by p.biometric_id, p.punch_at;
$$;

grant execute on function close_breaks_system(text[]) to anon, authenticated;
grant execute on function today_punches()            to anon, authenticated;
grant execute on function punches_on(date)           to anon, authenticated;
