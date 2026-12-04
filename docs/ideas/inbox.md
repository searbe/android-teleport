---
kind: inbox
---

# Inbox

## A new shape for the project (4 Dec 2026)

Tailscale, a server on the dev machine, and polling in work mode: now in the
[push to phone](../specs/push-to-phone.md) spec.

## Later, from the first design

From the 21 Oct 2026 design: what was left for after v1.

- **LAN fast path.** Prefer local Wi-Fi when the dev machine and phone are on the same LAN.
  - `teleport push` also serves its chunks on the LAN for a few minutes and includes
    `lan_urls: ["http://192.168.1.20:8765/?t=<one-time token>"]` in the build message.
  - The app tries the LAN source first (about 2 s connect timeout), then falls back to the relay.
  - Chunk and whole-file hashes make the source irrelevant for integrity.
  - The notification itself still goes via the relay WebSocket.
- **QR pairing.** `teleport pair` prints a QR code the app scans for the relay URL and device token.
- **Signing-cert allowlist.** The app keeps a list of signing-certificate fingerprints and refuses
  others, so a compromised relay can't push a brand-new package.
- **Multiple devices; multiple apps with a history;** "roll back to previous build".
- **Phone → agent feedback.** Reply to the notification with the next instruction. The WebSocket
  already gives a two-way channel for this.
- **Auto-install updates.** A toggle: the same no-dialog update path, minus my tap.
- **FCM as a wake-up signal only,** if the WebSocket's battery use or reliability disappoint.
  ⚠ conflicts with: no Google ([why](../why.md)).
- **A Claude Code Stop hook** that pushes after a successful build.

## Open questions
