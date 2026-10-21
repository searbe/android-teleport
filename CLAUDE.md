# Teleport

Push APKs from a dev machine (where an AI agent builds Android apps) to my phone over the internet,
where they're downloaded and installed automatically, with a notification saying what changed.

Full design: `docs/DESIGN.md` — read it before making structural changes, and update it when a
decision changes.

## Layout (planned)
- `app/` — Android app (Kotlin). Foreground service holds a WebSocket to the relay; downloads only
  changed chunks, verifies SHA-256, asks, installs via PackageInstaller.
- `relay/` — Python + aiohttp on a VPS behind Caddy. Chunk store, manifests, phone WebSocket.
- `cli/` — `teleport` CLI, Python 3 stdlib only, single file. Chunks the APK, uploads missing chunks.
  `teleport push app.apk -m "msg"`.

## Conventions
- Keep each part minimal; single user, no databases, no frameworks beyond what the platform needs.
- CLI: no third-party Python deps. Plain-text, line-oriented output (agents parse it).
- Secrets (upload token, device token, VPS env file) are never committed.
- Use the PackageInstaller session API, never the deprecated install intent. Any user confirmation
  must be surfaced via a notification, since we're usually in the background.

## Environment
- Dev machine: SteamOS desktop (read-only root; username "deck" is incidental). Only `python3`
  preinstalled; JDK, Android SDK, adb must be installed in user space under `~/`. Don't use `sudo pacman`.
  The AI agent and the `teleport` CLI both run here.
- Target phone: Google Pixel 9 Pro XL, stock Android.

## Hard requirements (from the owner)
- No Google/Firebase/Cloudflare: one fixed-price VPS only. Don't add hosted/metered services (DESIGN.md §8).
- Debug APKs are ~300 MB: transfers must be delta (chunked, DESIGN.md §4.4) with full-download fallback.
- Download automatically, install only on user tap.
- Cellular budget: 700 MB/day of Teleport downloads on metered networks; beyond that, ask (+700 MB per allow).

## Working style
- Keep `PROGRESS.md` up to date: update "Current state" and add a dated entry at the end of each chunk of work.
- Work in small, interruptible chunks: each chunk ends in a working state and a git commit, so work can
  stop at any point and resume from `PROGRESS.md` → "Next".
- Don't commit build outputs or secrets (see `.gitignore`).

## Build
- `. tools/env.sh` first (JDK 21, Android SDK, adb on PATH).
- Android app: `cd app && ./gradlew assembleDebug` (or `installDebug` with the phone connected).
