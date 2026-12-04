---
kind: plan
status: implementing
spec: ../specs/push-to-phone.md
sources: [app]
frozen_at:
---

# Android app: plan

Platform APIs only: no AndroidX, no HTTP library. `minSdk 34` (only my Pixel needs to run it).
Progress is tracked in [v1](v1.md) (P-03 onwards).

## Components

- **`MainActivity`:** the server's name, the work mode switch, "check now", the setup checklist, the
  data budget setting and recent builds.
- **`WorkService`:** a foreground service (`specialUse`) that exists while work mode is on. It shows
  the permanent notification, schedules the poll alarm and watches for an unmetered network.
- **`WorkTile`:** the quick-settings tile. It flips the same setting as the switch.
- **`Engine`:** one background thread that does a check: ask the server, plan, download, verify,
  notify. Everything that polls or taps "check now" goes through it, so two checks never overlap.
- **`Store`:** the APKs and manifests kept on the phone, and the index of chunks in them.
- **`InstallActivity`:** opened by the Install tap. It runs the PackageInstaller session and, being
  in the foreground, can open Android's confirmation dialog when Android asks for one.
- **`Receivers`:** the poll alarm, boot, and the notification buttons.

## Notifications

| Channel | Importance | For |
| --- | --- | --- |
| Work mode | min | The permanent foreground-service notification |
| Builds | high | "New build ready", "Installed", failures |
| Data budget | high | Over-budget prompts |
| Progress | low | Downloads |

## Invariants

- Nothing installs without the Install tap.
- Updates ask for `SessionParams.setRequireUserAction(USER_ACTION_NOT_REQUIRED)`.
- A partly downloaded build keeps its fetched chunks: a resumed download verifies what is in the
  part file and fetches only the rest.
- The phone keeps the last 2 APKs and their manifests per package.
