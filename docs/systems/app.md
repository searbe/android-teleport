---
kind: current
sources: [app/src/main]
---

# Android app

Platform APIs only: no AndroidX, no HTTP library. `minSdk 34`.

| File | Owns |
| --- | --- |
| `MainActivity.kt` | The one screen: server name, work mode switch, "check now", the download in progress, builds by app, setup checklist, budget |
| `Work.kt` | Work mode: `WorkService` (foreground, `specialUse`), the poll alarm, the tile, boot and notification-button receivers |
| `Engine.kt` | A check: ask `/latest`, plan, download, verify, notify. Also `Http` and `Net.metered` |
| `Store.kt` | The APKs and manifests kept on the phone, and the index of chunks in them |
| `InstallActivity.kt` | The Install tap: the PackageInstaller session, uninstall-then-install |
| `Notify.kt` | Every notification and its channel |
| `Look.kt` | Every colour, radius and text size, and the pieces the screen is built from (card, button, field, chip) |
| `Prefs.kt` | Settings, the budget counters, which builds are handled, recent builds |

## Rules

- **The look is Kiln's** (`~/Projects/kiln/assets/kiln-design-kit.png`, `crates/kiln/src/ui/theme.rs`):
  its greys by the same names, its blue as the one accent, cards with a 1 px line and 10 px corners,
  labelled buttons, drawn carets, light and dark following the system. `Look.kt` is the only place
  a colour, radius or text size is written. The primary button is ink, and there is one per card at
  most.

- **One check at a time.** Polls, "check now", the app opening and a network change all call
  `Engine.check`, which runs on one thread and drops a request while one is queued.
- **Work mode is switched in one place,** `WorkService.set`. The switch, the tile, the "Turn off"
  button and boot all call it.
- **Nothing installs without the Install tap.** Only `InstallActivity` creates a session, and only
  the notification's Install button or a row in recent builds opens it.
- **A build is handled once it is downloaded and offered.** A build that failed verification twice
  is marked failed and not retried until "check now".
- **A dropped connection isn't a failure.** A download runs on 4 connections, each asking for up to
  2 MB at a time. A connection that drops retries from the chunk it was on, up to 6 times in a row;
  if that fails the download stops, the part file stays, and a check is scheduled 20 s later (20
  times at most, then the next poll or tap).
- **Pause is a setting, not a state of the thread.** `Prefs.paused` holds the build's id; checks skip
  that build until Resume clears it. A paused or stopped download loses only its unfinished chunks
  (1 MB each at most).
- **The builds list is the server's list joined with the phone's.** Each check stores the server's
  `all` in `Prefs.catalog`. Tapping a build that isn't on the phone adds its id to `Prefs.wanted`,
  and the check downloads it after the newest builds. A wanted build never becomes "handled", so
  the newest build isn't offered again because of it.
- **Which build is installed** is `Prefs.installedId(pkg)`: the last one Teleport installed.

## Gotchas

- **Install runs in an Activity** because Android may answer a session with "ask the user", and only
  something in the foreground may open that dialog.
- **The no-dialog update needs `UPDATE_PACKAGES_WITHOUT_USER_ACTION`** in the manifest as well as
  `setRequireUserAction`. On the emulator (Android 17, API 37) the first install showed the dialog
  and the update did not.
- **Android draws apps edge to edge,** so the screen's root sets `fitsSystemWindows`.
- **Notifications are off on a fresh install.** The app asks for them the first time it opens, tells
  the server on every check (`/latest?notifications=0`), and announces any build downloaded while
  they were off once they're allowed. On the Pixel the first two builds downloaded and nothing showed.
- **Progress is counted as bytes arrive,** not per chunk: over Tailscale on mobile data the first
  real download ran at about 300 kbit/s, and one chunk can be 4 MB.
- **Metered is judged from the real networks, not the active one.** Tailscale is a VPN and a VPN can
  report itself metered whatever is underneath.
- **A new build needing no download is never held:** zero bytes can't go over the budget.
- **Teleport updating itself kills the process** before it hears the install worked. `BootReceiver`
  handles `MY_PACKAGE_REPLACED`: it turns work mode back on, and `Own.settle` marks Teleport's own
  builds installed, tells the server and takes down the notification. Without it the build stayed
  "downloaded" and was announced again and again.
- **The tile can start the service from the background** on the emulator. If Android refuses, the
  tile opens the app with the request instead.
- **The pairing code** is `Prefs.code`, copied into `Http.code` before each check and sent as
  `X-Teleport-Code`. A 401 becomes `NeedsCode` and a line telling me to run `teleport code`.
- **Other apps are hidden from Teleport** unless the manifest's `<queries>` asks for them. Without
  it `getLaunchIntentForPackage` returns nothing and "Installed - tap to open" did nothing on the Pixel.
- **Plain HTTP** needs `usesCleartextTraffic` ([0005](../decisions/0005-tailscale-and-polling.md)).
- **`-Pteleport.appId=… -Pteleport.versionCode=…`** builds the same app under another package, for
  something to push in tests.

## Notifications

| Channel | Importance | For |
| --- | --- | --- |
| Work mode | min | The permanent foreground-service notification |
| Builds | high | "New build ready", "Installed", failures |
| Data budget | high | Over-budget prompts |
| Downloads | low | Progress |
