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
| The whole loop without the phone | [The emulator](#the-emulator) |
| Docs | `python3 tools/check-docs.py` |

## The emulator

```text
. tools/env.sh
$ANDROID_HOME/emulator/emulator -avd teleport-test -no-window -no-audio -no-snapshot &
adb wait-for-device && adb reverse tcp:8765 tcp:8765
adb install -r app/build/outputs/apk/debug/teleport-debug.apk
```

- **The server's name in the app is `127.0.0.1`.** `adb reverse` forwards the port; `10.0.2.2` did
  not connect here.
- **Something to push:** `./gradlew assembleDebug -Pteleport.appId=dev.teleport.sample
  -Pteleport.versionCode=2`, and copy the APK aside before building the next version.
- **Mobile data:** `adb shell svc wifi disable`. Set the allowance to 0 in the app to make any
  download go over.
- **The tile:** `adb shell cmd statusbar add-tile dev.teleport.app/.WorkTile`, then `click-tile`.
- **A slow download,** to have time to pause it: start the server with `TELEPORT_SLOW=150`.
- **While a download is moving, `uiautomator dump` returns nothing.** Take a screenshot and tap by
  position instead.
- **Look:** `adb exec-out screencap -p > shot.png`, and
  `adb shell dumpsys notification --noredact` for notification text and buttons.

The app has no automated tests: every check of it so far was by hand on the emulator.

## Rules for tests

From Dictate and Kiln:

- **Tests test behaviour:** what a user or agent does and what they see, never how the code does it.
  If the code is reorganised and the behaviour stays the same, no test should need changing.
- **A test for a bug must fail without the fix.** Check that it does.
