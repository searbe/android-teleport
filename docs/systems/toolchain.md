---
kind: current
sources: [tools/env.sh, app/build.gradle.kts]
---

# Toolchain

The dev machine is SteamOS: read-only root, only `python3` preinstalled. Everything else is installed
in user space, with checksums verified, and `. tools/env.sh` puts it on `PATH`.

| Tool | Where |
| --- | --- |
| Temurin JDK 21 | `~/.local/opt/jdk21` |
| Android cmdline-tools, platform-tools (adb), `platforms;android-37.0`, build-tools 37.0.0 | `~/Android/Sdk` |

- **Build-tools 36.0.0 is there too.** The Android Gradle plugin installed it by itself.
- **`aapt2`** comes with build-tools; the CLI uses it to read an APK's package and versionCode.
- **The app** is a single-project Gradle build with the Gradle wrapper, the Android Gradle plugin's
  built-in Kotlin, package `dev.teleport.app`, a plain `android.app.Activity` and no AndroidX
  dependencies yet.

## Emulator

The AVD `teleport-test` (Android 17, the `google_apis_ps16k` x86_64 image) is in `~/.android/avd`.
How to use it is in [verification](../guides/verification.md#the-emulator).

## Signing

The app is signed with the default `~/.android/debug.keystore`. That key must stay the same once
Teleport is on the phone, or Teleport can't update itself: Android refuses an update signed with a
different key. Back it up ([debt](../debt.md)).
