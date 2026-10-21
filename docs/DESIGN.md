# Teleport — Design Document

**Status:** Draft v0.2 (2026-10-21)

## 1. Problem

I work with an AI coding agent on Android apps. I want to be away from my desk (e.g. walking
the dog), tell the agent to change something, and when it finishes, have the new build land on
my phone with a notification: *"New build ready: <summary>. Install?"* Then I test it and tell
the agent what to do next.

The loop I'm optimising is **agent finishes → APK on my phone → I'm using it**, with as few taps
and as little setup per project as possible.

## 2. Goals / Non-goals

**Goals**
- G1. One command from the agent's machine pushes an APK to my phone: `teleport push app.apk -m "Added dark mode"`.
- G2. Works anywhere over the internet (mobile data) — this is the v1 bar.
- G3. Phone is notified promptly (seconds), not on a long poll interval, with acceptable battery use.
- G4. Phone **always downloads automatically** (subject to the cellular budget, G7), then asks:
  *"New build: <msg> — Install?"*. Installing is my choice, with the fewest taps the OS allows
  (ideally just that one tap). Any OS permission/confirmation prompts are surfaced, not swallowed.
- G5. A notification tells me what the agent did, even if I don't install immediately.
- G6. Nobody else can push APKs to my phone.
- G7. **Cellular data budget:** on mobile data, Teleport may use up to 700 MB/day without asking.
  A download that would exceed it waits and asks me first; "allow" grants another 700 MB. Wi-Fi is unlimited.
- G8. **Predictable cost:** one small fixed-price VPS; no metered cloud services that could bill
  unexpectedly (§8).
- G9. **No Google/Cloudflare dependency.** Everything runs on my own VPS; the phone holds its own
  connection to it (no FCM).
- G10. **Send only what changed.** Debug APKs are ~300 MB; a typical iteration should transfer only
  the changed parts (target: tens of MB, not hundreds) — §4.4.

**Non-goals (for now)**
- Multiple users / teams, a web UI, release management, Play Store distribution.
- iOS.
- Installing on phones that aren't mine.

**Stretch (v2+)**
- S1. Prefer local Wi-Fi when the dev machine and phone are on the same LAN.
- S2. Multiple devices; multiple apps with a history; "roll back to previous build".
- S3. Phone → agent feedback channel (reply to the notification with next instruction). The
  WebSocket already gives us a two-way channel for this.

## 3. Architecture

```
 ┌───────────────────────┐  1. chunked upload       ┌──────────────────────────────┐
 │  Dev machine (SteamOS)│ ───────────────────────▶ │  Relay (my VPS)              │
 │  AI agent             │   (HTTPS, upload token)  │  Caddy (HTTPS) → Python app  │
 │   └─ teleport CLI     │                          │  - chunk store + manifests   │
 └───────────────────────┘                          │  - WebSocket to the phone    │
            ▲  (v2: LAN chunk server)               └──────────┬───────────────────┘
            │                                                  │ 2. "new build" over the
            │                                                  ▼    phone's open WebSocket
            │ 3b. LAN chunks (v2)                   ┌──────────────────────────────┐
            └────────────────────────────────────── │  Phone: Teleport app         │
                          3a. fetch missing chunks  │  - foreground service holding│
                              from relay (v1) ────▶ │    the WebSocket             │
                                                    │  - chunked downloader        │
                                                    │  - PackageInstaller          │
                                                    │  - notifications             │
                                                    └──────────────────────────────┘
```

| Part | Tech (proposed) | Responsibility |
|---|---|---|
| **CLI** `teleport` | Python 3, stdlib only (single file) | Chunk APK, upload missing chunks, attach message, print status. Later: LAN server. |
| **Relay** | Python 3 + `aiohttp` (HTTP + WebSocket in one process), behind Caddy for automatic HTTPS, run by systemd | Auth, chunk store, manifests, hold the phone's WebSocket, notify, collect status. |
| **App** | Kotlin, minimal Android app (one Activity + one foreground service), OkHttp for HTTP/WebSocket | Hold connection, receive, download changed chunks, verify, ask, install, notify. |

### 3.1 Why our own WebSocket (and not FCM / polling)
- **Decision: the phone keeps one WebSocket open to the relay** (the approach ntfy uses without Google).
  No Firebase project, no Google account involved; the same connection carries status back (and S3 later).
- The socket code is easy; *keeping it alive on Android* is the real work:
  - **Doze / app standby** would cut network access for a background app. Mitigation: a
    **foreground service** (type `specialUse`, fine for a sideloaded app) plus the app being exempt
    from battery optimisation ("Unrestricted" battery setting; setup screen deep-links to it).
  - **Persistent notification** is required for a foreground service. It goes on its own
    minimum-importance channel which I can collapse/hide in Android settings.
  - **Carrier NAT timeouts** silently kill idle TCP connections after a few minutes. Mitigation:
    WebSocket ping every ~2–4 min (tune on real cellular; each ping briefly wakes the radio — this is
    the main battery cost).
  - **Network changes** (Wi-Fi ↔ cellular, tunnels, airplane mode): reconnect immediately on
    `ConnectivityManager` callbacks, exponential backoff otherwise.
  - **Reboot:** restart on `BOOT_COMPLETED`.
  - **Missed messages:** on every (re)connect the phone sends `hello {last_build_id}` and the relay
    replies with anything newer. So a dropped connection delays a notification but never loses it.
- Trade-off accepted vs FCM: a small continuous battery cost and a permanent (hideable) notification,
  in exchange for no Google dependency. If reliability or battery turns out poor in practice, FCM
  can be added later purely as a wake-up signal without changing anything else.
- Polling stays as a fallback: "check now" button and a check whenever the app is opened.

### 3.2 Why a relay (and why a VPS)
The phone must be able to reach the builds from mobile data; the dev machine is behind NAT. A small
VPS gives a public, always-on endpoint with fixed pricing. One Python process handles both the HTTP
API and the WebSocket; Caddy terminates TLS with an automatic Let's Encrypt certificate.
Needs a DNS name: own domain or a free one (e.g. DuckDNS).

## 4. Flows

### 4.1 One-time setup
1. Rent a small VPS (e.g. Hetzner, ~€4–5/month, Debian/Ubuntu). Point a DNS name at it.
2. Run the deploy script (`relay/deploy.sh` over SSH): installs Caddy, Python venv + `aiohttp`,
   systemd unit, generates `UPLOAD_TOKEN` and `DEVICE_TOKEN` (random 256-bit) into the server's env file.
3. Build & sideload the Teleport app once (USB/adb).
4. In the app: enter relay URL + device token (or scan a QR printed by `teleport pair`). App walks
   through: notifications (Android 13+), "Install unknown apps" for Teleport, battery "Unrestricted".
   Service starts and connects.
5. `teleport login <relay-url> <upload-token>` on the dev machine (stored in `~/.config/teleport`).

### 4.2 Push (the main loop)
1. Agent builds the APK, runs `teleport push path/to/app-debug.apk -m "what changed"`.
2. CLI splits the APK into chunks (§4.4), computes the whole-file SHA-256, reads package name +
   versionCode (via `aapt2` from the SDK).
3. CLI sends the manifest to the relay; relay replies with the chunks it doesn't have; CLI uploads
   only those, then commits the build. (Upload is also delta — matters on home upload bandwidth.)
4. Relay records the build and sends over the phone's WebSocket:
   `{type: "build", id, package, version_code, sha256, size, message}`.
5. App fetches the build's manifest, works out which chunks it already has locally, and so knows
   the exact number of bytes to download **before downloading anything**. Cellular budget check (§4.5).
   Any older not-yet-downloaded build is cancelled — only the newest build matters.
6. Downloads missing chunks (progress notification), assembles the APK, verifies whole-file SHA-256.
7. Notification: *"New build ready: what changed"* with **Install** / **Later**.
   Install → §4.3. After install: *"✔ Installed — tap to open"*.
8. App reports status over the WebSocket: `downloading` / `held_for_budget` / `downloaded` /
   `installed` / `failed` (+ bytes transferred vs full size, for measuring the delta savings).
9. CLI prints the build id and (with `--wait`) follows status until `downloaded` or failure, so the
   agent can say "it's on your phone". (Installing is up to me, so the CLI doesn't wait for it.)

### 4.3 Installing — what Android will and won't let us do
- Sideloading requires the `REQUEST_INSTALL_PACKAGES` permission **and** the user enabling
  "Install unknown apps" for Teleport (one-time, Settings screen we deep-link to).
- We use the `PackageInstaller` session API (not the deprecated `ACTION_INSTALL_PACKAGE` intent).
- Installs start only when I tap **Install** on the "new build" notification (decision: auto-download,
  manual install).
- **First install of an app:** Android shows its own confirmation dialog. Since we may be in the
  background we can't pop an Activity; the `STATUS_PENDING_USER_ACTION` callback gives an Intent
  which we launch from the notification tap. = Install tap + system "Install" tap.
- **Updates (Android 12+):** `SessionParams.setRequireUserAction(USER_ACTION_NOT_REQUIRED)` skips
  the system dialog if Teleport is the app's *installer of record* (Teleport did the first install)
  and the app targets a recent SDK. So every later build = **just my one Install tap**.
  Target phone is a stock Pixel (no OEM extra prompts), so this should work as documented.
  ⚠ Verify exact conditions (target-SDK floor, throttling) in the spike on the actual phone.
- (Possible later toggle: "auto-install updates" — same mechanism, minus my tap.)
- **Signature must match** for updates. Debug builds from different machines have different debug
  keys → `INSTALL_FAILED_UPDATE_INCOMPATIBLE`. Mitigation: one shared debug keystore per project
  (documented in CLAUDE.md for agents); app surfaces this error clearly and offers "uninstall old & install".
- Downgrades (lower versionCode) are rejected — CLI warns; agents should bump or the app offers
  uninstall-and-reinstall.

### 4.4 Delta transfer (chunking)
Goal: only transfer the parts of the APK that changed since the build the phone already has.

- An APK is a zip. Between agent iterations usually only some entries change (e.g. `classes*.dex`);
  native libs, assets and resources are byte-identical — and stored at shifted offsets.
- **Content-defined chunking** (FastCDC-style rolling hash; min 256 KB / avg 1 MB / max 4 MB):
  chunk boundaries are picked from the content itself, so an insertion early in the file only
  changes the chunks around it, not every chunk after it. Each chunk is named by its SHA-256.
- **Manifest** per build: ordered list of `(sha256, length)` + whole-file SHA-256 and size.
  ~300 chunks × ~40 bytes ≈ 12 KB.
- **Only the CLI chunks.** The relay stores chunks by hash (deduplicated across builds). The phone
  never runs the chunking algorithm: it keeps the previous APK file(s) for each package *and* their
  manifests, so it knows the offset of every chunk it already holds. Delta = chunks in the new
  manifest not present in its local index.
- Assemble: write chunks in manifest order (copy local ones from the old APK, fetch the rest; fetch
  in batches via `POST /chunks` with a list of hashes, or one `GET /chunks/<sha>` each), verify
  each chunk hash, then the whole-file SHA-256.
- **Fallback:** no previous build locally, or any verification failure → download every chunk
  (= full APK). A corrupted build can never reach the installer.
- Phone storage: keep the last 2 APKs + manifests per package (~600 MB for a 300 MB app).
- Expected saving: unknown until measured on real consecutive builds (milestone 5). Guess:
  5–30 MB per typical iteration. Further help: build debug APKs for `arm64-v8a` only (Pixel), which
  can shrink a 300 MB debug APK dramatically if it bundles native libs for every ABI.

### 4.5 Cellular data budget
- Network type from `ConnectivityManager`: `NET_CAPABILITY_NOT_METERED` ⇒ Wi-Fi-like, unlimited.
  Anything metered (cellular, metered hotspot) counts against the budget.
- App keeps a per-day counter of **its own** bytes downloaded on metered networks (resets at local
  midnight) and an allowance, starting at 700 MB/day (configurable in settings).
- Size to download = sum of missing chunks (§4.4), known before any chunk is fetched.
  If `used_today + size > allowance` on a metered network, don't download. Notify:
  *"New build (85 MB to download) waiting — would go over today's 700 MB mobile-data budget.
  [Download anyway (+700 MB)] [Wait for Wi-Fi]"*. "Download anyway" raises today's allowance by 700 MB.
- A held build downloads automatically as soon as an unmetered network appears (network callback
  in the foreground service).
- Network switching mid-download: bytes are counted as they arrive; the download pauses (and asks) if
  it crosses the allowance. Chunks already fetched are kept, so resuming is free.
- WebSocket pings and manifests are tiny and not counted.

### 4.6 LAN fast path (v2)
- `teleport push` also serves its chunks on the LAN for a few minutes and includes
  `lan_urls: ["http://192.168.1.20:8765/?t=<one-time token>"]` in the build message.
- The app tries the LAN source first (~2 s connect timeout), falls back to the relay.
- Chunk + whole-file hashes make the source irrelevant for integrity.
- The notification itself still goes via the relay WebSocket.

## 5. Interfaces

### 5.1 CLI
```
teleport login <relay-url> <upload-token>
teleport push <apk> [-m MESSAGE] [--wait]                  # --wait: until downloaded on phone
teleport status [build-id]
teleport pair                                              # prints QR for the app (v1.1)
```
Exit code non-zero on upload failure (incl. relay caps hit); with `--wait`, non-zero if the phone
reports a download failure. `held_for_budget` is reported but is not a failure (exit 0, with a
message saying the build is waiting for Wi-Fi or my approval). Output is plain text, one line per
state change, so agents can read it (including "transferred 23 MB of 301 MB").

### 5.2 Relay HTTP API
| Method | Path | Auth | Purpose |
|---|---|---|---|
| `POST` | `/builds/prepare` | upload token | Send manifest → list of missing chunk hashes |
| `PUT` | `/chunks/<sha256>` | upload token | Upload one chunk (relay verifies hash) |
| `POST` | `/builds` | upload token | Commit build (manifest + message) → `{id}`; notifies phone. 413/429 when caps (§8) hit |
| `GET` | `/builds/<id>` | upload token | CLI reads status |
| `GET` | `/builds/<id>/manifest` | device token | Phone fetches manifest |
| `GET` | `/chunks/<sha256>` | device token | Phone fetches a chunk |
| `POST` | `/chunks` | device token | Phone fetches several chunks in one response (batch) |
| `GET` | `/builds/latest` | device token | Fallback "check now" / on app open |
| `GET` (WS) | `/ws` | device token | Phone's persistent connection |

Storage on the VPS disk: `chunks/<sha256>`, `builds/<id>.json` (manifest, message, status).
Keep the last 10 builds; garbage-collect chunks no longer referenced. Single user, no database.

### 5.3 WebSocket messages (JSON)
```
phone → relay  {"type":"hello","last_build_id":"01J…","app_version":3}
relay → phone  {"type":"build","id":"01J…","package":"com.example.app","version_code":42,
                "sha256":"…","size":301234567,"message":"Added dark mode","lan_urls":[]}
phone → relay  {"type":"status","id":"01J…","state":"downloaded","bytes":23456789}
both           WebSocket ping/pong frames for keep-alive
```

## 6. Android app

- `minSdk 34` (only my Pixel needs to run it), `targetSdk` = latest; Kotlin; OkHttp.
- Components:
  - `MainActivity` — setup checklist, connection status, last 10 builds, data budget setting.
  - `RelayService` — foreground service (`specialUse`): holds the WebSocket, reconnects, runs
    downloads (it's already foreground, so no separate worker needed), tracks the data budget,
    reacts to network changes.
  - `ChunkStore` — local index of chunks in previously downloaded APKs; assembles new APKs.
  - `InstallReceiver` — Install notification action → PackageInstaller session; result callback.
  - `BootReceiver` — starts `RelayService` after reboot.
- Permissions: `INTERNET`, `ACCESS_NETWORK_STATE`, `REQUEST_INSTALL_PACKAGES`, `POST_NOTIFICATIONS`,
  `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_SPECIAL_USE`, `RECEIVE_BOOT_COMPLETED`,
  `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`.
- Setup screen checks and deep-links each prerequisite with green ticks: notifications, unknown
  sources, battery unrestricted, relay reachable, WebSocket connected.
- Notification channels: "Connection" (min importance — the persistent one), "Builds" (high — the
  "agent finished" ping), "Data budget" (high — over-budget prompts), "Progress" (low).
- Notification actions: new build → **Install** / **Later**; over budget → **Download anyway (+700 MB)** /
  **Wait for Wi-Fi**; installed → tap opens the app.

## 7. Security
- Two secrets: *upload token* (dev machine → relay), *device token* (phone ↔ relay). Random 256-bit,
  in the relay's env file. Everything over HTTPS/WSS (Caddy).
- Chunks are verified by hash on upload (relay) and download (phone); whole APK verified by SHA-256
  before installing.
- Android enforces that updates are signed by the same key, so a compromised relay can't replace an
  existing app with a differently signed one — but it *could* push a brand-new package.
  Mitigation (v1.1): app keeps an allowlist of signing-cert fingerprints and refuses others.
- VPS: SSH keys only, firewall open for 22/80/443 only, unattended security upgrades.

## 8. Cost
- **VPS: fixed ~€4–5/month** (e.g. Hetzner's smallest shared-CPU instance: ~40 GB disk, 20 TB
  traffic included). No other paid or metered services.
- Our own caps keep the VPS healthy and far inside included traffic: max APK 500 MB, keep last 10
  builds, max 50 uploads/day, chunk GC. Even 50 full 300 MB downloads a day is ~450 GB/month — well
  under 20 TB.
- No Firebase, no Cloudflare: nothing else that could ever bill.

## 9. Development environment notes
- Dev machine: SteamOS (Arch-based, read-only root), x86_64, 16 cores / 60 GB RAM, ~800 GB free.
  The agent runs here too. Only `python3` is present. We install user-space (no sudo): JDK 17 +
  Android cmdline-tools (SDK, build-tools incl. `aapt2`, platform-tools incl. `adb`) under `~/`.
  Roughly 2–4 GB of downloads. (Node is no longer needed.)
- Relay can be developed and tested entirely on this machine (localhost, phone on same Wi-Fi) before
  any VPS exists.
- Teleport's own app must be built and installed once by hand; afterwards Teleport can update itself
  (it's just another APK — PackageInstaller updates the running app, which then restarts).

## 10. Milestones
0. **Toolchain:** JDK + Android SDK + adb in user space; build an empty app; install on the Pixel.
1. **Spike (de-risk installs):** minimal app that downloads an APK from a URL and installs via
   PackageInstaller, incl. the no-dialog update path. Run on the Pixel.
2. **Relay (local):** aiohttp HTTP API + WebSocket + chunk store, with caps; tested on localhost.
3. **CLI:** chunking, `login`, `push` (delta upload), `status`, `--wait`. Shared test vectors.
4. **App:** `RelayService` (WebSocket, reconnect, boot), chunked download + assembly, data budget,
   "Install?" notifications, status reports.
5. **Measure:** push two consecutive real builds of an actual project; record delta size and battery
   use over a day on cellular. Adjust ping interval / chunk sizes.
6. **VPS:** deploy script, Caddy, DNS; switch the phone to it.
7. **Agent integration:** snippet for Android projects' CLAUDE.md ("after a successful build, run
   `teleport push … -m <summary>`"; arm64-only debug builds; shared debug keystore), optionally a
   Claude Code Stop hook.
8. **v2:** LAN fast path, QR pairing, signing-cert allowlist, multi-device, phone → agent replies.

## 11. Decisions & open questions
**Decided (2026-10-21)**
- Phone: Google Pixel (owner said "Pixel 9 XL"; assumed Pixel 9 Pro XL), stock Android.
- Agent and CLI run on this SteamOS machine (so the v2 LAN path is "this machine ↔ phone").
- Builds download automatically; install only on my tap. Cellular budget 700 MB/day, +700 MB per "allow".
- Debug APKs are ~300 MB → delta transfer via content-defined chunking (§4.4).
- Relay on a small VPS (fixed monthly price). No Cloudflare.
- No FCM/Google: phone holds its own WebSocket in a foreground service (§3.1). FCM remains a
  possible later add-on as a wake-up signal only, if battery/reliability disappoint.

**Open**
1. VPS provider and DNS name (proposal: Hetzner + a free DuckDNS name, unless I already have a domain).
2. Battery cost of the keep-alive on cellular — measure in milestone 5.
