---
kind: inbox
---

# Inbox

## A new shape for the project (4 Dec 2026)

"I think this project is going to be about:"

- **Tailscale.** "mobile device on local network thanks to tailscale".
  ⚠ conflicts with: the relay on a public VPS ([0003](../decisions/0003-vps-relay.md)).
- **Check in with a local server.** "mobile device checks in with teleport server on local network".
  ⚠ conflicts with: the phone holding a WebSocket open ([0002](../decisions/0002-own-websocket-not-fcm.md)).
- **Pull and install.** "mobile device pulls and installs builds when they are available".
  ⚠ conflicts with: install only on my tap ([installing](../specs/installing.md)), if "installs"
  means without a tap.
- **Work mode.** "when mobile device is in work mode it pings every 60 maybe 120 secs".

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

- Where does the Teleport server run: the dev machine, or somewhere else on the tailnet?
- Does "installs" mean without a tap?
- What is work mode, and what does the phone do outside it?
- Do delta transfers and the cellular budget still matter over Tailscale?
