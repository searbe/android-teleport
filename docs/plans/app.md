---
kind: plan
status: implementing
spec: ../specs/push-to-phone.md
sources: [app]
frozen_at:
---

# Android app: plan

One Activity and one foreground service. `minSdk 34` (only my Pixel needs to run it), `targetSdk`
the latest, Kotlin, OkHttp. Today `app/` is an empty Activity; progress is tracked in [v1](v1.md)
(P-03 and P-06).

## Components

- **`MainActivity`:** the setup checklist, connection status, the last 10 builds, the data budget
  setting.
- **`RelayService`:** a foreground service (`specialUse`). It holds the WebSocket, reconnects, runs
  downloads (it is already foreground, so no separate worker is needed), tracks the data budget and
  reacts to network changes. What keeping it alive takes is in
  [0002](../decisions/0002-own-websocket-not-fcm.md).
- **`ChunkStore`:** a local index of the chunks in previously downloaded APKs. It assembles new APKs
  ([0004](../decisions/0004-chunked-delta-transfer.md)).
- **`InstallReceiver`:** the Install notification action starts a PackageInstaller session; it also
  receives the result ([installing](../specs/installing.md)).
- **`BootReceiver`:** starts `RelayService` after a reboot.

## Permissions

`INTERNET`, `ACCESS_NETWORK_STATE`, `REQUEST_INSTALL_PACKAGES`, `POST_NOTIFICATIONS`,
`FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_SPECIAL_USE`, `RECEIVE_BOOT_COMPLETED`,
`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`.

## Notifications

| Channel | Importance | For |
| --- | --- | --- |
| Connection | min | The permanent foreground-service notification |
| Builds | high | The "agent finished" ping |
| Data budget | high | Over-budget prompts |
| Progress | low | Downloads |

Actions: a new build has **Install** and **Later**. Over budget has **Download anyway (+700 MB)**
and **Wait for Wi-Fi** ([cellular budget](../specs/cellular-budget.md)). An installed build opens the
app on tap.

## Invariants

- First-install confirmation uses the Intent from the `STATUS_PENDING_USER_ACTION` callback, launched
  from the notification tap, never an Activity started from the background.
- Updates ask for `SessionParams.setRequireUserAction(USER_ACTION_NOT_REQUIRED)`.
- The phone keeps the last 2 APKs and their manifests per package.
