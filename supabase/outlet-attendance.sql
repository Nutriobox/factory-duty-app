-- ============================================================================
-- Outlet staff attendance (Delhi NCR eSSL machines, cloud-push to the bridge).
--
-- Each outlet's eSSL device pushes punches to the EC2 bridge. The bridge routes
-- any device that is NOT a factory gate or the washroom machine here, via
-- record_outlet_punch. A device auto-registers on its first punch and shows up
-- UNNAMED; an admin assigns it to an outlet in the app. Only NAMED devices'
-- punches count as attendance — so a stray/unknown device can't pollute data.
--
-- Attendance (present/absent, in-out, late, hours) is derived in the app from the
-- raw punches returned by outlet_punches_on(outlet, date).
--
-- Run once in the Supabase SQL editor (project lfclpcjqkwsxfeqfthzh). Safe to re-run.
-- ============================================================================

-- Devices the bridge has seen. outlet = null until an admin names it.
create table if not exists outlet_devices (
    serial     text primary key,
    outlet     text,
    first_seen timestamptz not null default now(),
    last_seen  timestamptz not null default now()
);
alter table outlet_devices enable row level security;

-- Raw outlet attendance punches (de-duplicated).
create table if not exists outlet_punches (
    serial       text not null,
    biometric_id text not null,
    punch_at     timestamptz not null,
    primary key (serial, biometric_id, punch_at)
);
alter table outlet_punches enable row level security;

-- Per-outlet shift window, for "late" + hours. Defaults applied if unset.
create table if not exists outlet_shift (
    outlet     text primary key,
    start_time time not null default '09:00',
    end_time   time not null default '18:00'
);
alter table outlet_shift enable row level security;

-- Bridge calls this for every outlet-device punch.
create or replace function record_outlet_punch(p_serial text, p_biometric_id text, p_punch_at timestamptz)
returns text
language plpgsql security definer set search_path = public as $$
begin
    insert into outlet_devices(serial, last_seen) values (p_serial, now())
    on conflict (serial) do update set last_seen = now();

    insert into outlet_punches(serial, biometric_id, punch_at)
    values (p_serial, p_biometric_id, p_punch_at)
    on conflict do nothing;
    if not found then return 'duplicate'; end if;
    return 'ok';
end;
$$;

-- Admin: every device the bridge knows (named + unnamed), newest activity first.
create or replace function list_outlet_devices()
returns table(serial text, outlet text, last_seen timestamptz, seconds_ago double precision)
language sql security definer set search_path = public as $$
    select serial, outlet, last_seen, extract(epoch from (now() - last_seen))
    from outlet_devices
    order by last_seen desc;
$$;

-- Admin: assign/rename a device to an outlet (admin token required). '' clears it.
create or replace function set_outlet_device(p_token uuid, p_serial text, p_outlet text)
returns void
language plpgsql security definer set search_path = public as $$
begin
    if not app_is_admin(p_token) then raise exception 'not authorized'; end if;
    update outlet_devices
       set outlet = nullif(trim(p_outlet), '')
     where serial = p_serial;
    if nullif(trim(p_outlet), '') is not null then
        insert into outlet_shift(outlet) values (trim(p_outlet)) on conflict do nothing;
    end if;
end;
$$;

-- Admin: delete a device and its punches (e.g. a bogus one).
create or replace function delete_outlet_device(p_token uuid, p_serial text)
returns void
language plpgsql security definer set search_path = public as $$
begin
    if not app_is_admin(p_token) then raise exception 'not authorized'; end if;
    delete from outlet_punches where serial = p_serial;
    delete from outlet_devices where serial = p_serial;
end;
$$;

-- Distinct named outlets (for the outlet picker).
create or replace function list_outlets()
returns table(outlet text)
language sql security definer set search_path = public as $$
    select distinct outlet from outlet_devices where outlet is not null order by outlet;
$$;

-- All punches at one outlet on one factory day (Asia/Kolkata), as local HH:MM:SS.
-- The app pairs these into in/out sessions and computes present/late/hours.
create or replace function outlet_punches_on(p_outlet text, p_date date)
returns table(biometric_id text, t text)
language sql security definer set search_path = public as $$
    select p.biometric_id,
           to_char(p.punch_at at time zone 'Asia/Kolkata', 'HH24:MI:SS') as t
    from outlet_punches p
    join outlet_devices d on d.serial = p.serial
    where d.outlet = p_outlet
      and (p.punch_at at time zone 'Asia/Kolkata')::date = p_date
    order by p.biometric_id, p.punch_at;
$$;

-- Per-outlet shift window (returns defaults if unset).
create or replace function get_outlet_shift(p_outlet text)
returns table(start_time text, end_time text)
language sql security definer set search_path = public as $$
    select to_char(coalesce(s.start_time, time '09:00'), 'HH24:MI'),
           to_char(coalesce(s.end_time,   time '18:00'), 'HH24:MI')
    from (select p_outlet as o) x
    left join outlet_shift s on s.outlet = x.o;
$$;

create or replace function set_outlet_shift(p_token uuid, p_outlet text, p_start text, p_end text)
returns void
language plpgsql security definer set search_path = public as $$
begin
    if not app_is_admin(p_token) then raise exception 'not authorized'; end if;
    insert into outlet_shift(outlet, start_time, end_time)
    values (p_outlet, p_start::time, p_end::time)
    on conflict (outlet) do update set start_time = excluded.start_time, end_time = excluded.end_time;
end;
$$;

grant execute on function record_outlet_punch(text, text, timestamptz)  to anon, authenticated;
grant execute on function list_outlet_devices()                         to anon, authenticated;
grant execute on function set_outlet_device(uuid, text, text)           to anon, authenticated;
grant execute on function delete_outlet_device(uuid, text)              to anon, authenticated;
grant execute on function list_outlets()                                to anon, authenticated;
grant execute on function outlet_punches_on(text, date)                 to anon, authenticated;
grant execute on function get_outlet_shift(text)                        to anon, authenticated;
grant execute on function set_outlet_shift(uuid, text, text, text)      to anon, authenticated;
