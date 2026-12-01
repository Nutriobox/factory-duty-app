-- ============================================================================
-- Device health heartbeats, shown as green/red lights on the phone's Live tab.
--
--   'washroom_machine' — the break biometric device. The EC2 bridge calls
--                        touch_device each time the device polls it (~1s), so if
--                        the device is off or off-network the heartbeat goes stale.
--   'imin_monitor'     — the washroom monitor app heartbeats itself every ~15s.
--
-- The phone reads get_device_status() and shows each device green when its last
-- heartbeat is recent, red otherwise.
--
-- Run once in the Supabase SQL editor (project lfclpcjqkwsxfeqfthzh). Safe to re-run.
-- ============================================================================
create table if not exists device_status (
    device    text primary key,
    last_seen timestamptz not null default now()
);
alter table device_status enable row level security;

create or replace function touch_device(p_device text)
returns void
language sql security definer set search_path = public as $$
    insert into device_status(device, last_seen)
    values (p_device, now())
    on conflict (device) do update set last_seen = now();
$$;

create or replace function get_device_status()
returns table(device text, seconds_ago double precision)
language sql security definer set search_path = public as $$
    select device, extract(epoch from (now() - last_seen)) as seconds_ago
    from device_status;
$$;

grant execute on function touch_device(text)   to anon, authenticated;
grant execute on function get_device_status()  to anon, authenticated;
