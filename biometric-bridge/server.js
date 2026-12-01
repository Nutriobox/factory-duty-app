// ---------------------------------------------------------------------------
// Sukhna Ops — eSSL/ZKTeco "ADMS / Cloud Push" receiver.
//
// The eSSL MB20 pushes each punch here (ZKTeco push protocol over HTTP). We
// forward each punch to Supabase apply_punch(biometric_id, punch_at), which
// TOGGLES the worker present/absent (and clears their allocation on punch-out).
// De-duplication is handled in the database by (biometric_id, punch_at).
//
// Node 18+ (global fetch). Env: SUPABASE_URL, SUPABASE_ANON_KEY, PORT, ALLOWED_SN.
// ---------------------------------------------------------------------------

const http = require("http");
const userSync = require("./user-sync");
// Optional secret for the /sync/* admin endpoints (?token=...).
const SYNC_TOKEN = (process.env.SYNC_TOKEN || "").trim();

const SUPABASE_URL = (process.env.SUPABASE_URL || "").replace(/\/+$/, "");
const SUPABASE_ANON_KEY = process.env.SUPABASE_ANON_KEY || "";
const PORT = parseInt(process.env.PORT || "8080", 10);
const ALLOWED_SN = (process.env.ALLOWED_SN || "").split(",").map((s) => s.trim()).filter(Boolean);
// The dedicated washroom machine's serial. Punches from it are stored as BREAK
// punches (record_break_punch), separate from attendance; every other serial
// toggles presence (apply_punch) as before.
const WASHROOM_SN = (process.env.WASHROOM_SN || "ADZV221360768").trim();
// Factory gate machines = the allow-listed serials except the washroom one.
// Any OTHER serial that pushes is treated as an outlet attendance device.
const GATE_SNS = ALLOWED_SN.filter((s) => s && s !== WASHROOM_SN);

if (!SUPABASE_URL || !SUPABASE_ANON_KEY) { console.error("Set SUPABASE_URL and SUPABASE_ANON_KEY."); process.exit(1); }
function log(...a) { console.log(new Date().toISOString(), ...a); }
let _hbAt = 0; function touchDevice() { const n = Date.now(); if (n - _hbAt < 8000) return; _hbAt = n; fetch(`${SUPABASE_URL}/rest/v1/rpc/touch_device`, { method: "POST", headers: { apikey: SUPABASE_ANON_KEY, Authorization: `Bearer ${SUPABASE_ANON_KEY}`, "Content-Type": "application/json" }, body: JSON.stringify({ p_device: "washroom_machine" }) }).catch(() => {}); }

async function applyPunch(biometricId, punchAt) {
  const res = await fetch(`${SUPABASE_URL}/rest/v1/rpc/apply_punch`, {
    method: "POST",
    headers: { apikey: SUPABASE_ANON_KEY, Authorization: `Bearer ${SUPABASE_ANON_KEY}`, "Content-Type": "application/json" },
    body: JSON.stringify({ p_biometric_id: biometricId, p_punch_at: punchAt }),
  });
  if (!res.ok) throw new Error(`apply_punch ${res.status}: ${await res.text()}`);
  return (await res.text()).replace(/"/g, "").trim(); // 'in' | 'out' | 'duplicate'
}

async function recordBreakPunch(biometricId, punchAt) {
  const res = await fetch(`${SUPABASE_URL}/rest/v1/rpc/record_break_punch`, {
    method: "POST",
    headers: { apikey: SUPABASE_ANON_KEY, Authorization: `Bearer ${SUPABASE_ANON_KEY}`, "Content-Type": "application/json" },
    body: JSON.stringify({ p_biometric_id: biometricId, p_punch_at: punchAt }),
  });
  if (!res.ok) throw new Error(`record_break_punch ${res.status}: ${await res.text()}`);
  return (await res.text()).replace(/"/g, "").trim(); // 'ok' | 'duplicate'
}

async function recordOutletPunch(serial, biometricId, punchAt) {
  const res = await fetch(`${SUPABASE_URL}/rest/v1/rpc/record_outlet_punch`, {
    method: "POST",
    headers: { apikey: SUPABASE_ANON_KEY, Authorization: `Bearer ${SUPABASE_ANON_KEY}`, "Content-Type": "application/json" },
    body: JSON.stringify({ p_serial: serial, p_biometric_id: biometricId, p_punch_at: punchAt }),
  });
  if (!res.ok) throw new Error(`record_outlet_punch ${res.status}: ${await res.text()}`);
  return (await res.text()).replace(/"/g, "").trim(); // 'ok' | 'duplicate'
}

const _userQueried = new Set(); // outlet serials we've asked to upload their user list
const _attlogPulled = new Set(); // outlet serials we've pulled today's attendance from
const _dumped = new Set(); // outlet serials whose first USERINFO body we've logged (diagnostic)

async function recordOutletUser(serial, biometricId, name) {
  const res = await fetch(`${SUPABASE_URL}/rest/v1/rpc/record_outlet_user`, {
    method: "POST",
    headers: { apikey: SUPABASE_ANON_KEY, Authorization: `Bearer ${SUPABASE_ANON_KEY}`, "Content-Type": "application/json" },
    body: JSON.stringify({ p_serial: serial, p_biometric_id: biometricId, p_name: name }),
  });
  if (!res.ok) throw new Error(`record_outlet_user ${res.status}`);
}

async function recordOutletUsers(serial, body) {
  const NL = String.fromCharCode(10), TAB = String.fromCharCode(9);
  let n = 0;
  for (const raw of body.split(NL)) {
    const line = raw.trim();
    if (!line) continue;
    let pin = "", name = "";
    for (const tok of line.split(TAB)) {
      // PIN may be prefixed inside OPERLOG records (e.g. "USER PIN=123"), so match anywhere.
      const ip = tok.indexOf("PIN=");
      if (ip >= 0 && !pin) pin = tok.slice(ip + 4);
      // Name must be its own field — never "FileName=" from the picture table.
      if (tok.startsWith("Name=")) name = tok.slice(5);
    }
    pin = pin.trim(); name = name.trim();
    // Ignore photo-filename "names" (PIN.jpg) — those come from the device's picture table.
    if (name && /\.(jpg|jpeg|png|bmp)$/i.test(name)) name = "";
    if (pin && name) { try { await recordOutletUser(serial, pin, name); n++; } catch (e) { log("outlet user failed", pin, e.message); } }
  }
  return n;
}

function handshake(sn) {
  // Gate machines get a real OPERLOG stamp (0 on first contact) so they upload
  // their users and fingerprints for the washroom sync; the washroom gets None.
  const oper = sn && sn !== WASHROOM_SN ? userSync.operStamp(sn) : "None";
  return [`GET OPTION FROM: ${sn}`, "ATTLOGStamp=None", `OPERLOGStamp=${oper}`, "ATTPHOTOStamp=None",
    "ErrorDelay=30", "Delay=1", "TransTimes=00:00;23:59", "TransInterval=1",
    "TransFlag=1111111111", "TimeZone=330", "Realtime=1", "Encrypt=0"].join("\n");
}

function readBody(req) {
  return new Promise((resolve) => { let d = ""; req.on("data", (c) => (d += c)); req.on("end", () => resolve(d)); });
}

const server = http.createServer(async (req, res) => {
  const url = new URL(req.url, "http://local");
  const path = url.pathname.replace(/\.aspx$/i, "");
  const sn = url.searchParams.get("SN") || "";
  const reply = (t) => { res.writeHead(200, { "Content-Type": "text/plain" }); res.end(t); };
  log("REQ", req.method, url.pathname, url.search);
  if (sn === WASHROOM_SN) touchDevice();

  // Outlet devices auto-register: no serial reject. Unknown serials go to the
  // outlet store (quarantined until an admin names them), never to factory presence.
  if (req.method === "GET" && path === "/iclock/cdata") { return reply(handshake(sn)); }
  if (req.method === "GET" && path === "/iclock/getrequest") {
    if (sn === WASHROOM_SN) {
      const cmds = userSync.commandsFor(sn);
      if (cmds) log("sending", cmds.split(String.fromCharCode(10)).length, "user-sync commands to washroom");
      return reply(cmds || "OK");
    }
    if (sn && !GATE_SNS.includes(sn)) {
      if (!_userQueried.has(sn)) {
        _userQueried.add(sn);
        log("querying user list from outlet device", sn);
        return reply("C:" + (Date.now() % 100000) + ":DATA QUERY USERINFO");
      }
      if (!_attlogPulled.has(sn)) {
        _attlogPulled.add(sn);
        const d = new Date(Date.now() + 330 * 60000).toISOString().slice(0, 10);
        log("pulling today's attendance from", sn, d);
        return reply("C:" + (Date.now() % 100000) + ":DATA QUERY ATTLOG StartTime=" + d + " 00:00:00" + String.fromCharCode(9) + "EndTime=" + d + " 23:59:59");
      }
    }
    return reply("OK");
  }
  if (req.method === "POST" && path === "/iclock/devicecmd") {
    const results = userSync.acknowledge(sn, await readBody(req));
    const failed = results.filter((r) => r.ret !== "0");
    log("device", sn, "acked", results.length, "commands", failed.length ? `(${failed.length} failed: ${JSON.stringify(failed)})` : "");
    return reply("OK");
  }
  if (path.startsWith("/sync/")) {
    if (SYNC_TOKEN && url.searchParams.get("token") !== SYNC_TOKEN) { res.writeHead(403); return res.end("forbidden"); }
    if (path === "/sync/resync") log("resync queued", userSync.resyncAll(WASHROOM_SN), "commands");
    res.writeHead(200, { "Content-Type": "application/json" });
    return res.end(JSON.stringify(userSync.status(), null, 2));
  }

  if (req.method === "POST" && path === "/iclock/cdata") {
    const table = (url.searchParams.get("table") || "").toUpperCase();
    const body = await readBody(req);
    if (table === "ATTLOG") {
      const rows = body.split("\n").map((l) => l.trim()).filter(Boolean);
      let ok = 0;
      for (const row of rows) {
        const f = row.split("\t");
        const pin = (f[0] || "").trim();
        // Device sends IST wall-clock time ("YYYY-MM-DD HH:MM:SS") with no zone.
        const raw = (f[1] || "").trim();
        const ts = raw ? raw.replace(" ", "T") + "+05:30" : "";
        if (!pin || !ts) continue;
        try {
          if (sn === WASHROOM_SN) {
            const bt = new Date().toISOString(); const r = await recordBreakPunch(pin, bt); ok++; log("break punch", pin, "@", bt, "(dev", ts + ") ->", r);
          } else if (GATE_SNS.includes(sn)) {
            const state = await applyPunch(pin, ts); ok++; log("punch", pin, "@", ts, "->", state);
          } else {
            const r = await recordOutletPunch(sn, pin, ts); ok++; log("outlet punch", sn, pin, "@", ts, "->", r);
          }
        } catch (e) { log("punch failed for", pin, e.message); }
      }
      return reply(`OK: ${ok}`);
    }
    if (["OPERLOG", "USERINFO", "FINGERTMP", "BIODATA"].includes(table)) {
      userSync.noteStamp(sn, url.searchParams.get("OpStamp") || url.searchParams.get("Stamp"));
      if (sn === WASHROOM_SN || GATE_SNS.includes(sn)) {
        const n = userSync.ingest(sn, table, body, WASHROOM_SN);
        if (n) log("user sync:", n, table, "records from", sn, "queued for washroom");
      } else if (table === "USERINFO" || table === "OPERLOG") {
        // The device carries its enrolled users (PIN + Name) inside OPERLOG/USERINFO.
        const dk = sn + ":" + table;
        if (!_dumped.has(dk)) { _dumped.add(dk); log("RAW", table, "from", sn, JSON.stringify(body.slice(0, 1600))); }
        const n = await recordOutletUsers(sn, body);
        if (n) log("outlet users:", n, "from", sn, table);
      }
      return reply("OK");
    }
    return reply("OK");
  }
  return reply("OK");
});
server.listen(PORT, () => log(`ADMS receiver listening on :${PORT}`));

// ---------------------------------------------------------------------------
// SavvyHRMS sync: every minute, read yesterday+today's punches from the HRMS
// API and push the set of workers whose latest punch is IN to sync_presence.
// Env: HRMS_URL, HRMS_USER, HRMS_PASS. An IN older than 16h counts as gone
// (forgotten punch-out). On any API error we skip, never wipe presence.
// ---------------------------------------------------------------------------
const HRMS_URL = process.env.HRMS_URL || "http://nutriobox.savvyhrms.com/PunchUtility/RestServiceImpel.svc/GetAllEmployeeListPunchDetails";
const HRMS_USER = process.env.HRMS_USER || "";
const HRMS_PASS = process.env.HRMS_PASS || "";
const SYNC_MS = 60_000;
const STALE_IN_MS = 16 * 3600_000;
const IST_MS = 330 * 60_000;

function istDate(offsetDays) { // dd/MM/yyyy in IST
  const d = new Date(Date.now() + IST_MS + offsetDays * 86400_000);
  const p = (n) => String(n).padStart(2, "0");
  return `${p(d.getUTCDate())}/${p(d.getUTCMonth() + 1)}/${d.getUTCFullYear()}`;
}

async function syncFromHrms() {
  const res = await fetch(HRMS_URL, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ UserName: HRMS_USER, Password: HRMS_PASS, fromDate: istDate(-1), ToDate: istDate(0) }),
  });
  if (!res.ok) throw new Error(`HRMS ${res.status}`);
  const rows = (await res.json())?.GetAllEmployeeListPunchDetailsResult?.EmployeeNutrioBox;
  if (!Array.isArray(rows)) throw new Error("HRMS: unexpected response");

  const latest = {}; // biometricId -> { at, mode }
  for (const r of rows) {
    const [dd, mm, yyyy] = (r.AttendanceDate || "").split("-");
    const at = Date.parse(`${yyyy}-${mm}-${dd}T${r.PunchTime}+05:30`);
    if (!r.BiometricId || isNaN(at)) continue;
    if (!latest[r.BiometricId] || at >= latest[r.BiometricId].at) latest[r.BiometricId] = { at, mode: r.Mode };
  }
  const now = Date.now();
  const ids = Object.keys(latest).filter((k) => latest[k].mode === "IN" && now - latest[k].at < STALE_IN_MS);

  const sb = await fetch(`${SUPABASE_URL}/rest/v1/rpc/sync_presence`, {
    method: "POST",
    headers: { apikey: SUPABASE_ANON_KEY, Authorization: `Bearer ${SUPABASE_ANON_KEY}`, "Content-Type": "application/json" },
    body: JSON.stringify({ p_ids: ids }),
  });
  if (!sb.ok) throw new Error(`sync_presence ${sb.status}: ${await sb.text()}`);
  log("hrms sync:", rows.length, "punches,", ids.length, "present");
}

if (HRMS_USER) {
  const tick = () => syncFromHrms().catch((e) => log("hrms sync failed:", e.message));
  tick();
  setInterval(tick, SYNC_MS);
} else {
  log("HRMS_USER not set; HRMS sync disabled.");
}
