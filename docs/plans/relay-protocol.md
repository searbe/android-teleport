---
kind: plan
status: implementing
spec: ../specs/push-to-phone.md
sources: []
frozen_at:
---

# Relay protocol: plan

What the CLI, relay and app say to each other. Nothing here is built yet; progress is tracked in
[v1](v1.md) (P-04 to P-06).

## HTTP API

| Method | Path | Auth | Purpose |
| --- | --- | --- | --- |
| `POST` | `/builds/prepare` | upload token | Send a manifest, get back the missing chunk hashes |
| `PUT` | `/chunks/<sha256>` | upload token | Upload one chunk. The relay verifies the hash |
| `POST` | `/builds` | upload token | Commit a build (manifest and message), get `{id}`. Notifies the phone. 413 or 429 when a cap is hit |
| `GET` | `/builds/<id>` | upload token | The CLI reads status |
| `GET` | `/builds/<id>/manifest` | device token | The phone fetches the manifest |
| `GET` | `/chunks/<sha256>` | device token | The phone fetches a chunk |
| `POST` | `/chunks` | device token | The phone fetches several chunks in one response |
| `GET` | `/builds/latest` | device token | The fallback: "check now", and on app open |
| `GET` (WS) | `/ws` | device token | The phone's persistent connection |

## WebSocket messages (JSON)

```text
phone → relay  {"type":"hello","last_build_id":"01J…","app_version":3}
relay → phone  {"type":"build","id":"01J…","package":"com.example.app","version_code":42,
                "sha256":"…","size":301234567,"message":"Added dark mode","lan_urls":[]}
phone → relay  {"type":"status","id":"01J…","state":"downloaded","bytes":23456789}
both           WebSocket ping/pong frames for keep-alive
```

On every connect the phone sends `hello` and the relay replies with any build newer than
`last_build_id`.

## Storage

On the VPS disk: `chunks/<sha256>` and `builds/<id>.json` (manifest, message, status). Keep the last
10 builds and garbage-collect chunks no longer referenced. Single user, no database.

## Invariants

- **Two secrets:** the upload token (dev machine → relay) and the device token (phone ↔ relay).
  Random 256-bit, in the relay's env file. Everything goes over HTTPS or WSS.
- **Chunks are verified by hash** on upload (relay) and on download (phone). The whole APK is
  verified by SHA-256 before installing.
- **Caps** ([0003](../decisions/0003-vps-relay.md)) are enforced at `POST /builds`.
- **VPS:** SSH keys only, a firewall open for 22, 80 and 443 only, unattended security upgrades.

## Risks

- Android only accepts an update signed by the same key, so a compromised relay can't replace an
  existing app with a differently signed one. It could push a brand-new package. The signing-cert
  allowlist in the [inbox](../ideas/inbox.md) closes that.
