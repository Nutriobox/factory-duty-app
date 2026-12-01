-- Process Flow Report → pending PMRs for the Stock Issue module.
--
-- The Sukhna Ops app (Stock Issue) reads pending PMRs from this table, filtered by
-- production_date. A PACT-box worker pulls the "Process Flow Report" from PACT and
-- UPSERTs rows here (service key, bypasses RLS); the app reads with the anon key.
-- Until that sync is live the app falls back to its built-in seed data.
--
-- Run once in the Supabase SQL editor.

create table if not exists public.stock_pending_pmr (
    pmr_no          text primary key,           -- PACT PMR voucher no, e.g. "26-27/9724"
    job_name        text not null,              -- "DAL MAKHNI (1 KG) 07-12-2026 4BATCH"
    bom_code        text not null,
    bom_name        text not null,
    batch_no        integer not null,
    production_date date not null,              -- the date the Stock Issue screen filters on
    -- items: jsonb array of the PMR's raw-material lines still to be issued:
    --   [{ "materialCode": "RM0012", "materialName": "Black Urad Dal",
    --      "uom": "KG", "pmrQty": 8, "issuedQty": 0 }, ...]
    items           jsonb not null default '[]'::jsonb,
    synced_at       timestamptz not null default now()
);

create index if not exists stock_pending_pmr_date_idx
    on public.stock_pending_pmr (production_date);

-- The app reads with the anon key, so allow read-only select.
alter table public.stock_pending_pmr enable row level security;

drop policy if exists stock_pending_pmr_read on public.stock_pending_pmr;
create policy stock_pending_pmr_read
    on public.stock_pending_pmr for select
    using (true);

-- Writes come only from the box worker's service key (which bypasses RLS) — no write
-- policy for anon/authenticated on purpose.

-- The app queries:
--   GET /rest/v1/stock_pending_pmr?production_date=eq.<yyyy-mm-dd>
--        &order=job_name,batch_no
--        &select=pmr_no,job_name,bom_code,bom_name,batch_no,production_date,items
--
-- Sync worker contract (to build on the PACT box, parallel to the BOM sync):
--   1. Open PACT → Inventory → Process Flow Report, pick production date(s).
--   2. For each pending PMR row, UPSERT into stock_pending_pmr keyed on pmr_no.
--   3. DELETE rows that PACT no longer lists as pending (fully issued / cancelled),
--      or set items = '[]'. The app also hides any PMR it has posted a challan for.
