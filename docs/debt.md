---
kind: debt
---

# Debt

What we knowingly cut while prototyping, and why it's fine for now. Pay it down at a checkpoint.

- **The app has no automated tests.** It was checked by hand on the emulator
  ([verification](guides/verification.md#the-emulator)). The CLI and server have `tests/test_cli.py`.
- **The tile wasn't checked after a self-update.** `cmd statusbar click-tile` stopped reaching it on
  the emulator once Teleport had updated itself; the switch in the app still worked.
- **A download in progress isn't cancelled when a newer build arrives.** It finishes, then the newer
  one starts. The spec says the older one is cancelled.
- **Polling with the screen off is unmeasured.** The alarm wakes the phone, but Android may delay it
  or cut the network unless battery use is set to unrestricted.
- **A download started with work mode off has no foreground service,** so Android may stop it if I
  leave the app. It resumes at the next check.
- **Notifications showed a blank white icon on the emulator** after the app's icon changed. Not
  chased: it may be the system's icon cache.
- **The app is signed with this machine's default debug key** (`~/.android/debug.keystore`), with no
  backup. Fine until Teleport is on the phone; after that, losing the key means it can't update
  itself ([toolchain](systems/toolchain.md)).
