-- ============================================================================
-- Sukhna Ops — live presence model (toggle on each punch).
-- Replaces the 6 AM–midnight day window. Run in the SQL Editor.
--
-- A worker's punch toggles them present/absent. Punch-in → present. Their next
-- punch → absent, and their duty-line allocation is cleared. Duplicate deliveries
-- of the same punch (same id + exact time) are ignored, so the toggle is safe.
-- ============================================================================

-- Who is present right now.
create table if not exists presence (
    biometric_id text primary key,
    since        timestamptz not null default now()
);
alter table presence enable row level security;

-- Every distinct physical punch, for de-duplication.
create table if not exists punch_events (
    biometric_id text not null,
    punch_at     timestamptz not null,
    primary key (biometric_id, punch_at)
);
alter table punch_events enable row level security;

-- Allocations are now keyed by worker (no day), cleared when they punch out.
drop table if exists allocations;
create table allocations (
    biometric_id text primary key,
    duty_line    text not null,
    allocated_by text,
    allocated_at timestamptz not null default now()
);
alter table allocations enable row level security;

-- Apply a punch: ignore duplicates, otherwise toggle presence (and clear the
-- allocation on punch-out). Called by the biometric receiver.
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
        delete from presence   where biometric_id = p_biometric_id;
        delete from allocations where biometric_id = p_biometric_id;
        return 'out';
    else
        insert into presence(biometric_id) values (p_biometric_id);
        return 'in';
    end if;
end;
$$;

-- Read sides for the app.
create or replace function present_ids()
returns table(biometric_id text)
language sql security definer set search_path = public as $$
    select biometric_id from presence;
$$;

create or replace function list_current_allocations()
returns table(biometric_id text, duty_line text)
language sql security definer set search_path = public as $$
    select biometric_id, duty_line from allocations;
$$;

create or replace function allocate_line(p_biometric_id text, p_duty_line text, p_by text default null)
returns void language sql security definer set search_path = public as $$
    insert into allocations(biometric_id, duty_line, allocated_by)
    values (p_biometric_id, p_duty_line, p_by)
    on conflict (biometric_id) do update
        set duty_line = excluded.duty_line, allocated_by = excluded.allocated_by, allocated_at = now();
$$;

create or replace function unallocate_line(p_biometric_id text)
returns void language sql security definer set search_path = public as $$
    delete from allocations where biometric_id = p_biometric_id;
$$;

-- Optional: clear everyone (e.g. a nightly reset, if you ever want one).
create or replace function reset_presence()
returns void language sql security definer set search_path = public as $$
    delete from presence;
    delete from allocations;
$$;

grant execute on function apply_punch(text, timestamptz)          to anon, authenticated;
grant execute on function present_ids()                           to anon, authenticated;
grant execute on function list_current_allocations()              to anon, authenticated;
grant execute on function allocate_line(text, text, text)         to anon, authenticated;
grant execute on function unallocate_line(text)                   to anon, authenticated;
grant execute on function reset_presence()                        to anon, authenticated;
