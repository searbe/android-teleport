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
| Server and CLI | `python3 tests/test_cli.py`: pushes builds and plays the phone against a real server on localhost |
| The whole loop without the phone | The emulator, which reaches this machine's server at `10.0.2.2:8765` |
| Docs | `python3 tools/check-docs.py` |

Two rules for tests, from Dictate and Kiln:

- **Tests test behaviour:** what a user or agent does and what they see, never how the code does it.
  If the code is reorganised and the behaviour stays the same, no test should need changing.
- **A test for a bug must fail without the fix.** Check that it does.
