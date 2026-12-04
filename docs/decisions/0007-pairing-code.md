---
kind: decision
---

# 0007. A pairing code, locked in the first time the phone shows it

- Amends: [0005](0005-tailscale-and-polling.md), which had no tokens.

## Context

The server answered anyone who could reach it. The phone now connects by the machine's local
address, so that is everyone on the home network. On 4 Dec 2026 the human asked: "Let's add some
basic shared secret at first-time setup".

## Decision

- **One code.** The server makes an 8-character code the first time it is needed and keeps it in
  the store (`code`, readable only by this user). `teleport code` prints it.
- **Typed once.** The human types it into the app, under Dev machine. The app sends it with every
  request (`X-Teleport-Code`). Capitals, spaces and the hyphen don't matter.
- **Open until paired.** The first request with the right code writes `paired`. From then on a
  request without the code gets 401: the list, a manifest, an APK, a status. Until then the server
  answers anyone, and every `teleport` command warns that it does.
- **A wrong code is refused at once,** paired or not, so a typo shows. The app's setup list says
  whether the dev machine is locked to its code.
- **`teleport code --new`** makes a new code and unpairs.
- **`/health` is answered only to this machine,** with no code: it is the CLI's own check.

## Consequences

- An app version without the code field keeps working until the phone is paired, so the version
  with the field can reach the phone through Teleport itself.
- Between first run and pairing, the server is as open as before. The warning is the only guard.
- The code is 8 characters from 31, sent in plain HTTP inside Tailscale or the home network. A wrong
  code costs the sender a second. It keeps out the curious, not someone recording the traffic.
  *(the agent's judgement of "basic")*

## Alternatives considered

- **Refuse everything until paired:** stricter, but the phone's current app has no field, so it
  could never fetch the app that does.
- **The first phone to ask is trusted, with nothing typed:** no typing, but anything on the network
  could be that first phone.
