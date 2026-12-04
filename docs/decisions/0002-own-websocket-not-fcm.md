---
kind: decision
---

# 0002. The phone keeps its own WebSocket open to the relay

Decided 21 Oct 2026. Superseded by [0005](0005-tailscale-and-polling.md).

## Context

The phone must hear about a build within seconds, with no Google account or Firebase project
involved ([why](../why.md)).

## Decision

The phone keeps one WebSocket open to the relay, the approach ntfy uses without Google. The same
connection carries status back.

The socket code is easy. Keeping it alive on Android is the real work:

- **Doze and app standby** would cut network access for a background app. So: a foreground service
  (type `specialUse`, fine for a sideloaded app), and the app exempt from battery optimisation (the
  "Unrestricted" battery setting, which the setup screen links to).
- **A persistent notification** is required for a foreground service. It goes on its own
  minimum-importance channel, which I can collapse or hide in Android settings.
- **Carrier NAT timeouts** silently kill idle TCP connections after a few minutes. So: a WebSocket
  ping every 2-4 minutes, tuned on real cellular. Each ping briefly wakes the radio, and this is the
  main battery cost.
- **Network changes** (Wi-Fi ↔ cellular, tunnels, airplane mode): reconnect immediately on
  `ConnectivityManager` callbacks, with exponential backoff otherwise.
- **Reboot:** restart on `BOOT_COMPLETED`.
- **Missed messages:** on every connect the phone sends `hello {last_build_id}` and the relay
  replies with anything newer. A dropped connection delays a notification but never loses it.

Polling stays as a fallback: a "check now" button, and a check whenever the app is opened.

## Consequences

- A small continuous battery cost and a permanent, hideable notification, in exchange for no Google
  dependency.
- If reliability or battery turns out poor in practice, FCM can be added later purely as a wake-up
  signal without changing anything else.

## Alternatives considered

- **FCM:** needs a Firebase project and a Google account.
- **Polling on an interval:** not prompt enough. The phone should be notified in seconds.
