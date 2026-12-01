# Sukhna Ops / Nutriobox — Project Handoff

_Snapshot for continuing in a new chat. Date: 2026-12-01._

## What this system is
A staff attendance + washroom-break monitoring system for a **factory** plus **multiple Delhi-NCR food outlets**, viewed in two Android apps. Biometric machines (eSSL/ZKTeco) push punches over the internet to a Node.js **bridge** on an EC2 box, which writes to **Supabase**; the phone app reads from Supabase.

## Components & locations
- **Phone app (Sukhna Ops):** `C:\Users\Admin\Downloads\sukhna-ops` — package `com.nutriobox.dutyallocation`. Kotlin + Jetpack Compose (Material3). Build: `.\gradlew.bat :app:assembleDebug`. Shareable debug APK delivered as `C:\Users\Admin\Downloads\SukhnaOps.apk`.
- **Washroom kiosk/monitor app:** package `com.nutriobox.dutyallocation.kiosk` (iMin screen) — in the `washroom-monitor` folder; holds the ZK fingerprint sync engine.
- **Bridge:** `C:\Users\Admin\Downloads\factory-duty-app\biometric-bridge\server.js` (+ `user-sync.js`). Runs on EC2 as a Windows service.
- **Supabase project:** `lfclpcjqkwsxfeqfthzh` (NOT `lezcgmnmcpgbecqtuqsg` — that was a wrong project used once by mistake). Access via anon key + SECURITY DEFINER RPCs granted to anon (RLS blocks direct table reads).

## Infrastructure / access
- **EC2 instance running the bridge:** `i-0e840cfd4e41c9950`, region `ap-south-1`, file at `C:\biometric-bridge\server.js`, service name **`biometric-bridge`** (NSSM). Bridge log: `C:\biometric-bridge\out.log`.
- Managed via **AWS SSM** `SendCommand` (AWS MCP tool `call_boto3`) running PowerShell on the box. Supabase URL + anon key live in the service env (registry `HKLM:\SYSTEM\CurrentControlSet\Services\biometric-bridge\Parameters` → `AppEnvironmentExtra`).
- **Deploy procedure (proven safe):** write new `server.js` via base64 → `[IO.File]::WriteAllBytes` → `Restart-Service biometric-bridge -Force` → if status ≠ Running, restore `.bak` and restart (rollback). Always `node --check` locally first. Backups on box: `server.js.bak-names2/3/4`.
- **Security group:** port **8080 open to 0.0.0.0/0** (approved by user) so outlet machines on any WiFi can push. Serial allow-list is the filter.
- Port note: `python` (not `python3`) on this Windows box.

## How data flows (important mental model)
- Device POSTs **outward** to the bridge (ZKTeco "ADMS/Cloud Push" over HTTP :8080) — no inbound access to outlet WiFi needed.
- `ATTLOG` = punches. `OPERLOG` = operation log, and **this is where enrolled user names live** (see below). `USERINFO` table is NOT sent by these devices.
- Bridge routing by serial: `WASHROOM_SN` (ADZV221360768) → break punches; `GATE_SNS` (allow-listed minus washroom) → factory presence `apply_punch`; **any other serial → outlet** (`record_outlet_punch`). Unknown outlet serials auto-register, quarantined until an admin names them — they never pollute factory presence.
- HRMS (SavvyHRMS) sync code exists but is **DISABLED** (no `HRMS_USER` env). Factory presence comes from direct gate pushes.

## Outlet Attendance feature (the recent major work — COMPLETE for pilot)
Goal: watch Delhi-NCR outlet staff attendance in the phone app via each outlet's eSSL machine.

**Pilot outlet:** Karkardooma, device serial **`RAG8262600266`**, named "Karkardooma" in-app.

### Supabase (both SQL files already run in project lfclpcjqkwsxfeqfthzh)
- `supabase/outlet-attendance.sql`: tables `outlet_devices`, `outlet_punches`, `outlet_shift`; RPCs `record_outlet_punch`, `list_outlet_devices`, `set_outlet_device`, `delete_outlet_device`, `list_outlets`, `outlet_punches_on`, `get_outlet_shift`, `set_outlet_shift`.
- `supabase/outlet-names.sql`: table `outlet_employees(biometric_id pk, name, serial, updated_at)`; RPCs `record_outlet_user`, `list_outlet_employees`.

### Phone app files (in sukhna-ops)
- `data/outlet/OutletModels.kt`, `data/outlet/OutletStore.kt` (incl. `listEmployees()`), `ui/outlet/OutletViewModel.kt`, `ui/outlet/OutletAttendanceScreen.kt`, `ui/outlet/OutletReportPdf.kt`.
- Wired in `ui/navigation/AppNavGraph.kt` (Routes.OUTLET), `ui/ops/OpsModel.kt` (tile key `outlet_attendance`), `ui/admin/UserAdminViewModel.kt` + `UserAdminScreen.kt` (per-user app-access key `outlet_attendance`).
- Attendance derivation in-app: sort punches, 30s mispunch debounce, first=arrival, late if arrival>shiftStart, hours from in/out pairs; ongoing session counted to `now` only for today.

### KEY DISCOVERY (saved to memory `outlet-names-in-operlog.md`)
eSSL outlet devices (ZAM70) **carry staff names inside OPERLOG**, not USERINFO. Lines look like:
`USER PIN=KKDCH19⇥Name=SAPSAP⇥Pri=0⇥...`
Bridge `recordOutletUsers()` parses OPERLOG (and USERINFO if present) for outlets: **PIN via `indexOf("PIN=")`** (the `USER ` prefix means not index 0), **Name via `startsWith("Name=")`** (so it never grabs `FileName=PIN.jpg` from the picture table), and drops any name ending `.jpg/.png/...`. Device re-uploads full OPERLOG on every bridge restart (handshake sends `OPERLOGStamp=0`; state is in-memory) and pushes new enrollments in realtime. The `DATA QUERY USERINFO` getrequest command is sent once per restart but this model ignores it — the OPERLOG re-upload is what delivers names. Also added a one-time `DATA QUERY ATTLOG StartTime/EndTime` pull per restart to recover a day's backlog punches.

### Current result (verified live today)
- **18 real names** in `outlet_employees`, e.g. KKD02→Simon Subba, KKDSR22→Rokohdila, KKDCH25→Abdul Aziz, KKDCH27→Rashmi, KKDRM28→Huma Shakeel, GGNRM01→Vinay Sharma, KKDCH14→Himanshu, KKDCH26→JOEY, ROSR27→Kundan Rawat, GGNRM01→Vinay Sharma, 1→Sujal. PINs are location/role codes (KKD=Karkardooma, SR=server, CH=chef, RM, TRN=trainee).
- Morning punches recovered via the ATTLOG pull (07:56/07:58 arrivals now present, not just the 12:21 one).
- Phone app shows real names on pull-to-refresh (installed APK already calls `list_outlet_employees`).

## Open / next items
1. **Roll out more outlets:** bridge auto-registers any new machine. User points that outlet's eSSL machine ADMS/cloud settings at the bridge server IP + port 8080; it appears in-app as a new device to name. (Pending user go-ahead.)
2. **Stray early-hours punches:** a few 00:59–01:01 AM taps appeared today (Simon Subba, Vinay Sharma, Himanshu, JOEY) — likely test taps; offered to filter early-hours noise, not yet done.
3. **Diagnostic cleanup:** a one-time `RAW OPERLOG` log line + `_dumped` set remain in `server.js`; harmless, remove on next bridge update.
4. Optional: scrub stray "Sujal"/PIN 1 entry (offered earlier, never requested).

## Earlier work already shipped this session (context)
Device on/off lights in Live tab; non-admins see only Live+Report in Washroom Break; allocations expire daily / clear on gate punch-out; remove-from-duty option; live app-access refresh without re-login (app_session RPC polled 15s); shareable APK; red over-time + lag fix in Live; report newest-first on screen but normal in PDF; per-shift schedules; multi-tone siren with upload + app-only volume; full-box green/red + bigger fonts on iMin monitor; per-user app-access keys gating hub tiles.

## Constraints to preserve
- Fingerprint/biometric templates stay on the bridge, NEVER sent to Supabase.
- User email `satvik@nutriobox.com` is private — never send to external services without approval.
- Confirm before anything outward-facing/irreversible.
