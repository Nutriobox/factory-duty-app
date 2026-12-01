# Sukhna Ops

Android app for **Sukhna Foods**. A parent hub — **Sukhna Ops** — that holds
multiple internal apps as tiles; each user sees only the tiles they're
authorized for. The first app is **Duty Allocation**: supervisors assign each
present worker to a daily duty line (Momo, Paratha, Oven, Butchery, …),
replacing the old random process.

- **Language / UI:** Kotlin + Jetpack Compose (Material 3)
- **Min Android:** 8.0 (API 26) · **Target/Compile:** API 35
- **Package:** `com.nutriobox.dutyallocation`

## Flow

1. **Login** — username + password. Session is remembered across restarts.
2. **Sukhna Ops hub** — a grid of app tiles, filtered to the user's allowed apps.
   A logout button is top-right. Admins (users with `user_admin`) also see a
   **User Management** tile to create/edit/delete users and set their app access
   — saved straight to Supabase. Admin actions are authorized by the session
   token issued at login, so only an admin can manage users.
3. **Duty Allocation** (first tile) → its own landing with two actions:
   - **Allocate Department** — searchable list of everyone present today;
     **Unallocated** workers on top, allocated ones grouped under their duty
     line; a dropdown per worker assigns a line (or *Unallocate*). Each row shows
     the worker's HR department.
   - **View Departments** — a tile per duty line showing who's on it today.

## Demo logins (local build)

Set in `data/auth/SeedUsers.kt`, for trying the app before Supabase is wired.
**Change these before real use.**

| Username | Password | Access |
|---|---|---|
| `admin` | `sukhna@admin1` | Duty Allocation |
| `supervisor` | `sukhna@sup1` | Duty Allocation |

## The duty day (6 AM → midnight)

Allocations are keyed to a duty day that starts at **6 AM** (`data/BusinessDay.kt`).
An allocation made at 2 PM Monday and one made at 1 AM early Tuesday both belong
to Monday's duty day; at 6 AM Tuesday a fresh day begins and the list is empty
again on its own.

## Roster & attendance

- **Roster:** `data/Roster.kt` — the **244 active employees** generated from the
  HRMS export `Report (13).xls` (resigned/relieved filtered out). Each carries
  `id` (employee code), `name`, `biometricId`, and `department`.
- **Present today:** currently seeded — everyone active is treated as present
  (`SeededAttendanceProvider`). The biometric feed replaces this later, matching
  punches to `Employee.biometricId`.

## Build & run

Open the folder in **Android Studio** and press Run, or:

```bash
./gradlew :app:assembleDebug   # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:installDebug    # install on a connected device/emulator
```

## Clean seams for the backend (local now → Supabase later)

Everything runs on-device today; three interfaces are the drop-in points:

When `SUPABASE_URL` + anon key are set, `DutyApp` uses the Supabase
implementations for all three; otherwise the local ones. Wired in
`DutyApp.onCreate()`.

| Concern | Local (no creds) | Supabase (configured) |
|---|---|---|
| **Login + per-app access** | `LocalAuthRepository` + `SeedUsers` | `SupabaseAuthRepository` → `app_login` RPC ✅ live |
| **Allocations** | `LocalAllocationRepository` (Room) | `SupabaseAllocationRepository` — shared, live across phones (polls every 4s) ✅ |
| **Attendance** | `SeededAttendanceProvider` (all present) | `SupabaseAttendanceProvider` — reads biometric punches; falls back to all-active until the machine is live |

**Allocation conflicts:** `allocate_duty` is last-write-wins (a supervisor can
re-assign a worker). Strict first-assignment-wins (FIFO) can be added if needed.

## Apps (tiles)

Defined in `ui/ops/OpsModel.kt` (`AppModule`). Add a tile by adding an enum entry
and a nav route. Duty lines live in `data/DutyLine.kt` (24 of them).

## Project layout

```
app/src/main/java/com/nutriobox/dutyallocation/
├─ DutyApp.kt                 # app container — swap Supabase / biometric here
├─ MainActivity.kt
├─ data/
│  ├─ Employee.kt, DutyLine.kt, Roster.kt, BusinessDay.kt
│  ├─ AttendanceProvider.kt   # biometric seam
│  ├─ auth/                   # User, AuthRepository, LocalAuthRepository, SeedUsers
│  ├─ local/                  # Room: entity, DAO, database
│  └─ repo/                   # AllocationRepository + local implementation
└─ ui/
   ├─ theme/
   ├─ navigation/AppNavGraph.kt   # login gate + routes
   ├─ auth/                       # LoginScreen + view model
   ├─ ops/                        # Sukhna Ops hub (tiles) + AppModule
   ├─ home/ · allocate/ · view/   # Duty Allocation app
```

## Supabase setup (users + access)

The app uses Supabase for login when credentials are present; otherwise it uses
the local demo logins above. To go live:

1. Create a Supabase project (or reuse one): https://supabase.com → New project.
2. **SQL Editor**, run these three (safe to re-run):
   - `supabase/schema.sql` — users + login
   - `supabase/data.sql` — allocations + attendance
   - `supabase/admin.sql` — session tokens, in-app user admin, and the **Mayank**
     admin account (`mayank` / `1234` — change it from the app)
3. **Settings → API** → copy the **Project URL** and the **anon public** key.
4. Put them in `local.properties` (already stubbed):
   ```
   SUPABASE_URL=https://xxxxxxxx.supabase.co
   SUPABASE_ANON_KEY=eyJhbGci...
   ```
5. Rebuild. The app now authenticates against Supabase.

Add or change users anytime from the SQL editor — no app change:
```sql
select set_app_user('ramesh', 'Ramesh Kumar', 'theirPassword', array['duty_allocation']);
```

Security: passwords are hashed with pgcrypto and verified inside `app_login`
(SECURITY DEFINER). RLS is on with no anon policies, so the anon key can't read
the user table or hashes directly — only call the login function.

## Still to come

- **Biometric device bridge** — the machine's cloud-server push lands at a domain
  endpoint (an Edge Function) that calls `record_punch`. The exact adapter
  depends on the machine's **brand/model** (protocol); the Supabase side
  (`biometric_punches`, `record_punch`, `present_biometric_ids`) and the app's
  read side are already in place.
- **Strict FIFO** on first assignment, if you want it over last-write-wins.
