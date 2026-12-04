---
kind: guide
---

# Verification

A build that compiles doesn't verify behaviour. Run the thing and look. Say what you checked and
what you didn't.

| Change | Check |
| --- | --- |
| The app builds | `. tools/env.sh`, then `cd app && ./gradlew assembleDebug` |
| What the app does | `./gradlew installDebug` with the Pixel connected (`adb devices` lists it), then use it on the phone |
| Installs, notifications, staying connected, the data budget | On the Pixel itself. What Android allows is only known there |
| Relay and CLI | On this machine: the relay on localhost, the phone on the same Wi-Fi. No VPS needed |
| Docs | `python3 tools/check-docs.py` |

There are no automated tests yet. When they arrive, two rules come from Dictate and Kiln:

- **Tests test behaviour:** what a user or agent does and what they see, never how the code does it.
  If the code is reorganised and the behaviour stays the same, no test should need changing.
- **A test for a bug must fail without the fix.** Check that it does.

The CLI and the app must agree on chunk hashes and manifests: the plan calls for shared test vectors
([v1](../plans/v1.md)).
