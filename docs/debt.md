---
kind: debt
---

# Debt

What we knowingly cut while prototyping, and why it's fine for now. Pay it down at a checkpoint.

- **The app is signed with this machine's default debug key** (`~/.android/debug.keystore`), with no
  backup. Fine until Teleport is on the phone; after that, losing the key means it can't update
  itself ([toolchain](systems/toolchain.md)).
