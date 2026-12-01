# Sukhna Ops — Biometric bridge (eSSL MB20 → Supabase)

Tiny server that receives the **eSSL MB20**'s cloud-push punches and writes them
to Supabase, so a worker putting their finger on the machine shows up as
"present today" in the app within seconds.

```
 MB20  ──push (HTTP, /iclock/cdata)──►  this receiver  ──record_punch──►  Supabase
                                                                              │
                                                              app reads present_biometric_ids
```

The receiver speaks the ZKTeco/eSSL "ADMS" push protocol and is verified: a punch
posted in the device's format lands in Supabase and reads back through
`present_biometric_ids`.

## What it does

- `GET /iclock/cdata` → returns the handshake options the device expects.
- `GET /iclock/getrequest` → `OK` (no device commands).
- `POST /iclock/cdata?table=ATTLOG` → parses each TAB-separated punch row
  (`PIN  timestamp  …`), computes the duty day (6 AM boundary, like the app), and
  calls Supabase `record_punch(PIN, dateKey)`. Other tables are acknowledged.

The **PIN** the device reports is used directly as the worker's `biometricId`, so
**each worker must be enrolled on the MB20 under the same ID as their
`BIOMETRIC_ID` in the roster** (e.g. `FCTLSV25`). If the device uses numeric PINs
instead, we add a PIN→worker mapping — tell me which it is.

## Run it

Node 18+. Set the env (copy `.env.example` → `.env`, or set in your host):

```
SUPABASE_URL=https://lfclpcjqkwsxfeqfthzh.supabase.co
SUPABASE_ANON_KEY=<anon public key>
PORT=8080
ALLOWED_SN=<device serial number>   # optional; locks it to your machine
```

```bash
npm start        # or: node server.js
```

Keep it alive in production with pm2 or a systemd service.

## Go-live checklist

1. **Host it** on a small always-on server with a public IP (AWS Lightsail or a
   micro EC2 fits — ~₹300–450/mo — and matches your existing AWS setup). Install
   Node, copy this folder, set the env, start it, and **open inbound TCP on your
   `PORT`** (e.g. 8080) in the security group / firewall.
2. **Subdomain:** in Wix → Domains → DNS records, add an **A record**
   `attend` → your server's public IP, giving `attend.sukhnafoods.com`.
   (If Wix won't add an external A record, we can point the device straight at the
   server's IP instead.)
3. **On the MB20:** Menu → Comm → **Cloud Server / ADMS**:
   - Enable Domain Name: **ON**
   - Server Address: `attend.sukhnafoods.com`
   - Server Port: **8080** (must match `PORT`)
   - Enable Proxy: **OFF**
   - Make sure the machine has internet, and its time + timezone are correct (IST).
4. **Enroll workers** on the device using the IDs that match the roster (see above).

## HTTPS (optional)

The device pushes over plain HTTP by default. For HTTPS on 443, put nginx +
Let's Encrypt in front of this receiver, or use an SSL proxy; start with HTTP to
get it working, then add TLS.

## Security notes

- Set `ALLOWED_SN` to your device's serial so only it is accepted.
- `record_punch` can only insert a punch (no read of other data), so the exposure
  of the HTTP endpoint is limited; still, prefer HTTPS and `ALLOWED_SN` for
  production.

## Gate → washroom user sync

Workers enrolled on the **gate machines** are copied automatically to the
**washroom machine** (`WASHROOM_SN`), so anyone can punch there without a second
enrollment, and the break shows under their name in the app and on the Washroom
Monitor screen.

How it works (all through this same server, `user-sync.js`):

1. When a gate machine first connects, the handshake asks it to upload **every
   user it holds** (name, card, fingerprint templates, face/other biometrics).
   After that it uploads each new or changed enrollment as it happens.
2. The server stores them in `sync-state.json` (next to `server.js`) and queues
   `DATA UPDATE USERINFO / FINGERTMP / BIODATA` commands for the washroom machine.
3. The washroom machine collects the commands on its next poll (every few
   seconds) and confirms each one. Unconfirmed commands are resent after 3 minutes.
4. Enrollments made *on* the washroom machine are never copied back to the gates.

The PIN stays the same, so a washroom punch maps to the same `biometric_id` as
the gate punch, and `record_break_punch` files it under the right worker.

**Setup**

- All three machines must point at this server (Comm → Cloud Server / ADMS),
  e.g. the local server's IP on the factory WiFi and the same port.
- If you use `ALLOWED_SN`, list **both gate serials and the washroom serial**.
- Optional: set `SYNC_TOKEN` to protect the admin pages below.
- Use the same machine model/firmware (MB20) everywhere. Fingerprint templates
  only work between devices with the same algorithm version.

**Check / repair**

- `http://<server>:<port>/sync/status?token=...` shows how many workers and
  fingerprints are stored and how many are still waiting for the washroom machine.
- `http://<server>:<port>/sync/resync?token=...` re-sends everyone to the washroom
  machine (use after it is reset or replaced).
- To force a gate to upload all its users again, delete its serial from
  `"stamps"` in `sync-state.json` and restart the server.

`sync-state.json` contains **biometric templates**. It never leaves this server
(it is not sent to Supabase). Keep it private, back it up, and don't commit it.
