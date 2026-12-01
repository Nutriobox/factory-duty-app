-- ============================================================================
-- Washroom Monitor alarm settings — controlled from the phone app, read by the
-- iMin monitor. The phone sets the volume (0–100) and which notification tone to
-- play, and can upload custom audio tones. The monitor polls this and plays the
-- selected tone at the set volume; the iMin's own volume buttons are ignored.
--
-- Custom tones are stored as base64 audio right here (no storage bucket needed).
-- Keep uploads short (a few seconds) — they travel as base64 over one request.
--
-- Run this in the Supabase SQL editor (safe to re-run).
-- ============================================================================

-- Single-row config the phone writes and the monitor reads.
--   data = { "volume": 85, "tone": "factory", "customTones": [ {id,name} ] }
create table if not exists alarm_config (
    id         text primary key default 'default',
    data       jsonb not null default '{}'::jsonb,
    updated_at timestamptz not null default now()
);
alter table alarm_config enable row level security;

-- Uploaded custom tones (base64 audio). Listed by id+name; bytes fetched on demand.
create table if not exists alarm_tones (
    id         text primary key,
    name       text not null,
    audio_b64  text not null,
    created_at timestamptz not null default now()
);
alter table alarm_tones enable row level security;

create or replace function get_alarm_config()
returns jsonb
language sql security definer set search_path = public as $$
    select coalesce((select data from alarm_config where id = 'default'), '{}'::jsonb);
$$;

create or replace function set_alarm_config(p_data jsonb)
returns void
language plpgsql security definer set search_path = public as $$
begin
    insert into alarm_config(id, data, updated_at)
    values ('default', p_data, now())
    on conflict (id) do update set data = excluded.data, updated_at = now();
end;
$$;

-- Tone library (names only — not the audio bytes).
create or replace function list_alarm_tones()
returns table (id text, name text)
language sql security definer set search_path = public as $$
    select id, name from alarm_tones order by created_at;
$$;

-- One tone's audio (base64); the monitor caches it by id.
create or replace function get_alarm_tone(p_id text)
returns text
language sql security definer set search_path = public as $$
    select audio_b64 from alarm_tones where id = p_id;
$$;

create or replace function add_alarm_tone(p_id text, p_name text, p_b64 text)
returns void
language plpgsql security definer set search_path = public as $$
begin
    insert into alarm_tones(id, name, audio_b64)
    values (p_id, p_name, p_b64)
    on conflict (id) do update set name = excluded.name, audio_b64 = excluded.audio_b64;
end;
$$;

create or replace function delete_alarm_tone(p_id text)
returns void
language sql security definer set search_path = public as $$
    delete from alarm_tones where id = p_id;
$$;

grant execute on function get_alarm_config()                   to anon, authenticated;
grant execute on function set_alarm_config(jsonb)              to anon, authenticated;
grant execute on function list_alarm_tones()                   to anon, authenticated;
grant execute on function get_alarm_tone(text)                 to anon, authenticated;
grant execute on function add_alarm_tone(text, text, text)     to anon, authenticated;
grant execute on function delete_alarm_tone(text)              to anon, authenticated;
