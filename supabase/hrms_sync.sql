-- ============================================================================
-- Sukhna Ops — presence synced from SavvyHRMS (replaces the punch toggle).
-- The EC2 bridge reads the HRMS punch API every minute and sends the full list
-- of workers whose latest punch is IN. This makes `presence` exactly that list;
-- anyone who dropped out (punched OUT) loses their duty-line allocation.
-- Run once in the Supabase SQL Editor.
-- ============================================================================

create or replace function sync_presence(p_ids text[])
returns integer
language plpgsql security definer set search_path = public as $$
begin
    delete from allocations where not (biometric_id = any(p_ids));
    delete from presence    where not (biometric_id = any(p_ids));
    insert into presence(biometric_id)
    select distinct unnest(p_ids)
    on conflict (biometric_id) do nothing;
    return (select count(*) from presence);
end;
$$;

grant execute on function sync_presence(text[]) to anon, authenticated;
