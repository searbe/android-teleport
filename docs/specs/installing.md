---
kind: spec
status: building
---

# Installing a build

What happens between a build finishing its download and the app being on the phone, and what
Android will and won't let Teleport do.

## Why

- **Download automatically, install only on my tap** ([why](../why.md)).
- **Fewest taps the OS allows,** ideally just that one.
- **Prompts are surfaced, not swallowed.** Teleport is usually in the background, so any OS
  permission or confirmation reaches me through a notification.

## What I see and do on the phone

- **Once:** enable "Install unknown apps" for Teleport. The setup screen links to it.
- **Each build:** tap **Install** on the "new build" notification. Nothing installs before that tap.
- **First install of an app:** Android shows its own confirmation dialog. Teleport can't open a
  screen from the background, so tapping the notification opens that dialog. That is the Install tap
  plus the system's "Install" tap.
- **Updates:** just my one Install tap, with no system dialog. Android 12 and later allow this when
  Teleport did the first install of the app (it is the installer of record) and the app targets a
  recent SDK. The phone is a stock Pixel with no extra manufacturer prompts, so this should work as
  documented.

## What the agent sees and does

- **One shared debug keystore per project.** Updates must be signed with the same key. Debug builds
  from different machines have different debug keys, and Android refuses them
  (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`).
- **Bump versionCode.** Android rejects downgrades. The CLI warns about a lower versionCode.

## Edge cases

- **Signature mismatch:** the app says so clearly and offers "uninstall old & install".
- **Downgrade:** the app offers uninstall-and-reinstall.

## Out of scope

- Installing without my tap ([inbox](../ideas/inbox.md)).
- The deprecated install intent. Teleport uses the PackageInstaller session API only.

## Done when

*(inferred from the design; not yet agreed as the test)*

- On the Pixel, a first install takes the Install tap and the system dialog, and each later build
  of that app takes the Install tap alone.
- A build signed with a different key, and one with a lower versionCode, each produce a clear
  message and the offer to uninstall and reinstall.

## Open questions

- The exact conditions for the no-dialog update (the target-SDK floor, any throttling). Verify them
  on the actual phone before building on them.
