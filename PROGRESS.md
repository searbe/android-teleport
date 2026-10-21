# Progress Log

Newest entries at the top. Each entry: date, milestone (see docs/DESIGN.md §10), what was done,
what's next. Work is done in small, committed chunks so it can be interrupted at any point;
"Next" always says exactly where to resume.

## Current state
- **Milestone:** 0 — Toolchain (done except installing on the phone)
- **Next:** connect the Pixel via adb (Wireless debugging pairing, or USB), `./gradlew installDebug`
  from `app/`, confirm it launches. Then milestone 1 (install spike).

---

## 2026-10-21 — Milestone 0: toolchain
- Installed in user space (checksums verified): Temurin JDK 21.0.12.1 → `~/.local/opt/jdk21`;
  Android cmdline-tools, platform-tools (adb), `platforms;android-37.0`, build-tools 37.0.0 (+36.0.0,
  auto-installed by AGP) → `~/Android/Sdk`. `tools/env.sh` puts them on PATH.
- `app/`: minimal single-project Gradle build (Gradle 9.8.2 wrapper, AGP 9.4.1 with built-in Kotlin,
  compileSdk/targetSdk 37, minSdk 34, package `dev.teleport.app`, plain `android.app.Activity`, no
  AndroidX deps yet). `./gradlew assembleDebug` → 2.4 MB APK. ✅
- Signing: default `~/.android/debug.keystore` for now. Must stay stable (back it up) or Teleport
  can't update itself later.
- No phone connected yet (`adb devices` empty).

## 2026-10-21 — Design
- Wrote `docs/DESIGN.md` (v0.2) and `CLAUDE.md` with the owner.
- Key decisions: VPS relay (no Google/Cloudflare), phone holds a WebSocket in a foreground service,
  chunked delta transfer for ~300 MB APKs, auto-download + install-on-tap, 700 MB/day cellular budget.
- Initialised git repo.
