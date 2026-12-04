---
kind: spec
status: building
---

# Cellular data budget

On mobile data, Teleport downloads up to 700 MB a day without asking. A download that would go over
waits and asks me first.

## Why

- **Debug APKs are about 300 MB,** and builds download automatically ([why](../why.md)).
- **Wi-Fi is unlimited.**

## What I see and do on the phone

- **Under the budget:** nothing. Builds download.
- **Over it:** the build doesn't download. A notification says, for example: "New build (85 MB to
  download) waiting - would go over today's 700 MB mobile-data budget", with **Download anyway
  (+700 MB)** and **Wait for Wi-Fi**.
- **Download anyway** raises today's allowance by 700 MB.
- **A held build downloads by itself** as soon as an unmetered network appears, while work mode is
  on. With work mode off it waits until I open the app.
- **The allowance** starts at 700 MB a day and can be changed in settings.

## What the agent sees and does

A held build is reported as held for the budget. It is not a failure
([push to phone](push-to-phone.md)).

## Rules

- **Metered or not** comes from Android: an unmetered network is unlimited. Anything metered
  (cellular, a metered hotspot) counts against the budget.
- **The counter** is Teleport's own bytes downloaded on metered networks that day. It resets at local
  midnight.
- **The size is known before anything is fetched:** it is the sum of the chunks the phone doesn't
  have. If used today plus that size is over the allowance on a metered network, don't download.
- **Polls and manifests** are tiny and not counted.

## Edge cases

- **The network changes mid-download.** Bytes are counted as they arrive. The download pauses and
  asks if it crosses the allowance. Chunks already fetched are kept, so resuming costs nothing.

## Out of scope

## Done when

*(inferred from the design; not yet agreed as the test)*

- On a metered network, a build that fits downloads without asking, and one that would cross the
  allowance waits and asks.
- "Download anyway" adds 700 MB and the download proceeds.
- A held build downloads when the phone joins Wi-Fi, with no tap.

## Open questions
