---
kind: inbox
---

# Inbox

## A new shape for the project (4 Dec 2026)

Tailscale, a server on the dev machine, and polling in work mode: now in the
[push to phone](../specs/push-to-phone.md) spec.

## Rust (4 Dec 2026)

- **Rust for the CLI and server.** "Maybe use rust instead of python".
  ⚠ conflicts with: the CLI is Python, standard library only ([cli](../systems/cli.md)).

## Later, from the first design

From the 21 Oct 2026 design: what was left for after v1.

- **QR pairing.** `teleport pair` prints a QR code the app scans for the server's name.
- **A home widget for work mode,** if the tile isn't enough.
- **Signing-cert allowlist.** The app keeps a list of signing-certificate fingerprints and refuses
  others, so a compromised server can't push a brand-new package.
- **Multiple devices; multiple apps with a history;** "roll back to previous build".
- **Phone → agent feedback.** Reply to the notification with the next instruction.
- **Auto-install updates.** A toggle: the same no-dialog update path, minus my tap.
- **A Claude Code Stop hook** that pushes after a successful build.

## Open questions
