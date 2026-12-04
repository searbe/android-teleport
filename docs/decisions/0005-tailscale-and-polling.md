---
kind: decision
---

# 0005. The phone reaches a server on the dev machine over Tailscale, and polls it in work mode

- Supersedes: [0002](0002-own-websocket-not-fcm.md), [0003](0003-vps-relay.md)

## Context

On 4 Dec 2026 the human reshaped the project: "mobile device on local network thanks to tailscale",
"mobile device checks in with teleport server on local network", "when mobile device is in work mode
it pings every 60 maybe 120 secs", and "on this machine 'teleport foo.apk' or similar is all that is
needed".

## Decision

- **No server on the internet.** The Teleport server runs on the dev machine. The phone reaches it
  through Tailscale, by the machine's Tailscale name.
- **The CLI and the server share a folder.** `teleport foo.apk` writes the build into the store on
  disk; the server only serves it. Nothing is uploaded.
- **The server starts itself.** The CLI starts it if it isn't answering.
- **The phone polls.** In work mode it asks for new builds every 60 seconds. Out of work mode it asks
  only when the app is opened.
- **No tokens.** Tailscale decides who can reach the server. The server listens on `127.0.0.1` and,
  when the machine has one, its Tailscale address. *(the agent's call)*
- **Plain HTTP.** Tailscale encrypts the traffic, so there is no certificate to manage.
  *(the agent's call)*

## Consequences

- No VPS, DNS name, Caddy, tokens or upload caps.
- A build pushed while work mode is off waits until the phone next asks. The CLI says when the phone
  last checked in.
- Tailscale is a hosted service the human chose. It replaces "one fixed-price VPS".
- The dev machine must be awake. Tailscale must be on the phone and either on the dev machine or
  routing to its network: the human's phone reaches the home network through Tailscale, and connects
  to the machine's local address (4 Dec 2026).
- Polling needs the phone to wake every minute. Work mode is a foreground service with an exact
  alarm; how it behaves with the screen off for hours is unmeasured.
- Any device in the tailnet can fetch builds and post status.

## Alternatives considered

- **The WebSocket of 0002:** prompt, but it must be held open all day. Polling only in work mode is
  the human's choice.
- **A background service installed on the dev machine:** the agent's first recommendation. Starting
  the server from the CLI needs no install step.
