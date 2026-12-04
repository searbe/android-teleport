---
kind: decision
---

# 0003. A relay on one small fixed-price VPS

Decided 21 Oct 2026. Superseded by [0005](0005-tailscale-and-polling.md).

## Context

The phone must be able to reach builds from mobile data, and the dev machine is behind NAT. The
human wants a predictable cost and no Google or Cloudflare ([why](../why.md)).

## Decision

- **One small VPS** gives a public, always-on endpoint at a fixed price: about €4-5 a month (for
  example Hetzner's smallest shared-CPU instance, with about 40 GB of disk and 20 TB of traffic
  included).
- **One Python process** handles both the HTTP API and the WebSocket. Caddy terminates TLS with an
  automatic Let's Encrypt certificate. It needs a DNS name: my own domain or a free one such as
  DuckDNS.
- **Our own caps** keep the VPS healthy and far inside the included traffic: APKs up to 500 MB, the
  last 10 builds kept, 50 uploads a day, garbage collection of unreferenced chunks. Even 50 full
  300 MB downloads a day is about 450 GB a month.
- **No other paid or metered services.** No Firebase, no Cloudflare: nothing else that could ever
  bill.

## Consequences

- The relay can be developed and tested entirely on the dev machine (localhost, phone on the same
  Wi-Fi) before any VPS exists.
- A VPS to keep patched.

## Alternatives considered

- **Hosted or metered services** (Cloudflare, Firebase): ruled out by the human. They could bill
  unexpectedly.

## Open

- The VPS provider and DNS name. Proposal: Hetzner and a free DuckDNS name, unless I already have a
  domain.
