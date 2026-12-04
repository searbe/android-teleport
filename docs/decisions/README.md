---
kind: guide
---

# Decisions

Lasting choices someone would otherwise ask about in six months: a real alternative was rejected, or
the effects reach far. Number them in order from [`_template.md`](_template.md). A record that
exists is accepted. To change one, write a new record that supersedes it.

| # | Decision |
| --- | --- |
| [0001](0001-working-process.md) | The working process is Kiln's, in the lighter form Little Vehicle Steal uses |
| [0002](0002-own-websocket-not-fcm.md) | The phone keeps its own WebSocket open to the relay; no FCM, no polling. Superseded by 0005 |
| [0003](0003-vps-relay.md) | A relay on one small fixed-price VPS, with our own caps. Superseded by 0005 |
| [0004](0004-chunked-delta-transfer.md) | Delta transfer by content-defined chunking; only the CLI chunks. Amended by 0006 |
| [0005](0005-tailscale-and-polling.md) | The phone reaches a server on the dev machine over Tailscale and polls it in work mode; supersedes 0002 and 0003 |
| [0007](0007-pairing-code.md) | A pairing code, typed into the app once; the server locks to it the first time the phone shows it; amends 0005 |
| [0006](0006-chunks-from-the-zip.md) | Chunks follow the APK's zip entries and are fetched as byte ranges; amends 0004 |
