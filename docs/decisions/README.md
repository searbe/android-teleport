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
| [0002](0002-own-websocket-not-fcm.md) | The phone keeps its own WebSocket open to the relay; no FCM, no polling |
| [0003](0003-vps-relay.md) | A relay on one small fixed-price VPS, with our own caps |
| [0004](0004-chunked-delta-transfer.md) | Delta transfer by content-defined chunking; only the CLI chunks |
