// ---------------------------------------------------------------------------
// Gate → washroom user sync (ADMS push protocol).
//
// The gate machines upload their users (name, card, password) and biometric
// templates (fingerprint FP / FINGERTMP, face and other BIODATA) to this
// server. We keep the latest copy of each worker in a local JSON file and queue
// "DATA UPDATE ..." commands for the washroom machine, which it picks up on its
// next /iclock/getrequest poll. So a worker enrolled on a gate can punch on the
// washroom machine with the same PIN, and the break lands under their name.
//
// The templates are biometric data: they stay in the local file on this
// server (never sent to Supabase). Keep that file private and backed up.
// ---------------------------------------------------------------------------

const fs = require("fs");
const path = require("path");

const STATE_FILE = process.env.SYNC_STATE_FILE || path.join(__dirname, "sync-state.json");
const RESEND_MS = 3 * 60_000;      // resend a command the device never acknowledged
const BATCH = 20;                  // commands per getrequest poll

let state = { users: {}, stamps: {}, queue: [], nextId: 1 };
try { state = { ...state, ...JSON.parse(fs.readFileSync(STATE_FILE, "utf8")) }; } catch (_) { /* first run */ }

let saveTimer = null;
function save() {
  clearTimeout(saveTimer);
  saveTimer = setTimeout(() => {
    const tmp = STATE_FILE + ".tmp";
    fs.writeFileSync(tmp, JSON.stringify(state));
    fs.renameSync(tmp, STATE_FILE);
  }, 500);
}

// "USER PIN=12\tName=Ram\tPri=0" -> { kind: "USER", f: { PIN: "12", Name: "Ram", Pri: "0" } }
function parseLine(line) {
  const sp = line.indexOf(" ");
  if (sp < 0) return null;
  const kind = line.slice(0, sp).trim().toUpperCase();
  const f = {};
  for (const part of line.slice(sp + 1).split("\t")) {
    const eq = part.indexOf("=");
    if (eq > 0) f[part.slice(0, eq).trim()] = part.slice(eq + 1).trim();
  }
  return { kind, f };
}
const pinOf = (f) => (f.PIN ?? f.Pin ?? f.pin ?? "").trim();
const fmt = (fields) => Object.entries(fields).map(([k, v]) => `${k}=${v ?? ""}`).join("\t");

function userCmd(u) {
  return "DATA UPDATE USERINFO " + fmt({
    PIN: u.PIN, Name: u.Name || "", Pri: u.Pri || "0", Passwd: u.Passwd || "",
    Card: u.Card || "", Grp: u.Grp || "1", TZ: u.TZ || "0000000100000000", Verify: u.Verify || "0",
  });
}
function fpCmd(pin, fp) {
  return "DATA UPDATE FINGERTMP " + fmt({ PIN: pin, FID: fp.FID, Size: fp.Size || String((fp.TMP || "").length), Valid: fp.Valid || "1", TMP: fp.TMP });
}
function bioCmd(b) { return "DATA UPDATE BIODATA " + fmt(b); }

function enqueue(target, cmd) {
  // Replace an older pending copy of the same record instead of piling up.
  const key = cmd.split("\t")[0] + "|" + (cmd.match(/\t(FID|No|Index|Type)=[^\t]*/g) || []).join("");
  state.queue = state.queue.filter((q) => !(q.target === target && q.key === key));
  state.queue.push({ id: state.nextId++, target, key, cmd, sentAt: 0 });
}

/** A gate machine POSTed OPERLOG / USERINFO / FINGERTMP / BIODATA rows. */
function ingest(sn, table, body, washroomSn) {
  if (!washroomSn || sn === washroomSn) return 0; // never copy washroom enrollments back
  let n = 0;
  for (const raw of body.split("\n")) {
    const line = raw.trim();
    if (!line) continue;
    // USERINFO/FINGERTMP tables may send rows without the "USER"/"FP" prefix.
    const p = parseLine(/^[A-Z]+ /.test(line) ? line : `${table === "FINGERTMP" ? "FP" : "USER"} ${line}`);
    if (!p) continue;
    const pin = pinOf(p.f);
    if (!pin) continue;
    const u = (state.users[pin] ||= { user: null, fp: {}, bio: {}, from: sn });
    u.from = sn;
    if (p.kind === "USER") {
      u.user = { ...p.f, PIN: pin }; enqueue(washroomSn, userCmd(u.user)); n++;
    } else if (p.kind === "FP" || p.kind === "FINGERTMP") {
      if (!p.f.TMP) continue;
      u.fp[p.f.FID || "0"] = p.f; enqueue(washroomSn, fpCmd(pin, p.f)); n++;
    } else if (p.kind === "BIODATA" || p.kind === "FACE") {
      if (!p.f.TMP && !p.f.Tmp) continue;
      const k = `${p.f.Type || ""}_${p.f.No || p.f.FID || ""}_${p.f.Index || ""}`;
      u.bio[k] = p.f; enqueue(washroomSn, bioCmd(p.f)); n++;
    }
  }
  if (n) save();
  return n;
}

/** Commands for a device polling /iclock/getrequest, as "C:<id>:<cmd>" lines. */
function commandsFor(sn) {
  const now = Date.now();
  const due = state.queue.filter((q) => q.target === sn && now - q.sentAt > RESEND_MS).slice(0, BATCH);
  if (!due.length) return null;
  for (const q of due) q.sentAt = now;
  save();
  return due.map((q) => `C:${q.id}:${q.cmd}`).join("\n");
}

/** Device result POSTed to /iclock/devicecmd: "ID=5&Return=0&CMD=DATA" per line. */
function acknowledge(sn, body) {
  const results = [];
  for (const line of body.split("\n")) {
    const p = new URLSearchParams(line.trim());
    const id = parseInt(p.get("ID"), 10), ret = p.get("Return");
    if (!id) continue;
    results.push({ id, ret });
    // Return=0 is success. Drop failures too (logged) so a bad template can't block the queue.
    state.queue = state.queue.filter((q) => !(q.target === sn && q.id === id));
  }
  if (results.length) save();
  return results;
}

/** Re-queue every stored worker for the washroom machine (e.g. after it was reset). */
function resyncAll(washroomSn) {
  let n = 0;
  for (const [pin, u] of Object.entries(state.users)) {
    if (u.user) { enqueue(washroomSn, userCmd(u.user)); n++; }
    for (const fp of Object.values(u.fp)) { enqueue(washroomSn, fpCmd(pin, fp)); n++; }
    for (const b of Object.values(u.bio)) { enqueue(washroomSn, bioCmd(b)); n++; }
  }
  save();
  return n;
}

/** OPERLOG stamp to hand a gate in the handshake: 0 the first time, so it uploads every user it holds. */
function operStamp(sn) { return state.stamps[sn] ?? "0"; }
function noteStamp(sn, stamp) { if (stamp && state.stamps[sn] !== stamp) { state.stamps[sn] = stamp; save(); } }

function status() {
  const users = Object.values(state.users);
  return {
    workers: users.length,
    withName: users.filter((u) => u.user?.Name).length,
    fingerprints: users.reduce((a, u) => a + Object.keys(u.fp).length, 0),
    otherBiometrics: users.reduce((a, u) => a + Object.keys(u.bio).length, 0),
    pendingForWashroom: state.queue.length,
    gates: Object.keys(state.stamps),
  };
}

module.exports = { ingest, commandsFor, acknowledge, resyncAll, operStamp, noteStamp, status };
