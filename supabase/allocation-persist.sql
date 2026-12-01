-- ============================================================================
-- Keep a worker's duty-line allocation through break-out punches.
--
-- WHY: the Washroom Break app needs a worker to stay "on duty" (and keep their
-- duty line) while they step out for a break. The original apply_punch cleared
-- the allocation on every punch-out, so a worker on a break vanished from both
-- the duty View and the break Live list.
--
-- CHANGE: apply_punch still toggles presence on each punch, but no longer deletes
-- the allocation. The allocation now represents "assigned for the day" and is
-- cleared only by unallocate_line or reset_presence (run reset at end of day).
--
-- Run this in the Supabase SQL editor (safe to re-run). It only redefines
-- apply_punch; presence/allocation tables and the other RPCs are unchanged.
-- ============================================================================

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
        delete from presence where biometric_id = p_biometric_id;   -- off the floor (break or home)
        return 'out';                                               -- allocation is kept
    else
        insert into presence(biometric_id) values (p_biometric_id);
        return 'in';
    end if;
end;
$$;
