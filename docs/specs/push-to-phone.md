---
kind: spec
status: building
---

# Push a build to the phone

One command on the dev machine sends an APK to my phone, which downloads it and asks whether to
install it. For me, away from my desk, and for the agent that built the app.

## Why

- **The loop.** Agent finishes → APK on my phone → I'm using it, with as few taps and as little
  setup per project as possible ([why](../why.md)).
- **Anywhere.** It works over the internet, on mobile data. That is the bar for v1.
- **Prompt.** The phone is notified within seconds, not on a long poll interval, with acceptable
  battery use.
- **I know what the agent did,** even if I don't install straight away: the notification says.
- **Only me.** Nobody else can push APKs to my phone.
- **Predictable cost, no Google or Cloudflare** ([0002](../decisions/0002-own-websocket-not-fcm.md),
  [0003](../decisions/0003-vps-relay.md)).
- **Send only what changed.** A typical iteration should transfer tens of MB, not hundreds
  ([0004](../decisions/0004-chunked-delta-transfer.md)).

## What I see and do on the phone

One-time setup:

1. Rent a small VPS and point a DNS name at it. Run the deploy script, which installs the relay and
   generates the upload token and the device token.
2. Build the Teleport app and sideload it once, over USB. After that Teleport can update itself: it
   is just another APK.
3. In the app, enter the relay URL and device token. The app walks through each prerequisite with a
   green tick and a link to the right settings screen: notifications, "Install unknown apps" for
   Teleport, battery "Unrestricted", relay reachable, connected.
4. On the dev machine, `teleport login <relay-url> <upload-token>`.

Each build:

- **It downloads by itself,** with a progress notification, subject to the
  [cellular budget](cellular-budget.md).
- **"New build ready: <what changed>"** with **Install** and **Later**. Install is covered in
  [installing](installing.md). Afterwards: "Installed - tap to open".
- **Only the newest build matters.** An older build that hasn't downloaded yet is cancelled.

The app's screen shows the setup checklist, connection status, the last 10 builds and the data
budget setting. A "check now" button, and opening the app, ask the relay for the latest build.

A permanent notification says Teleport is connected. It is on its own channel so I can hide it.

## What the agent sees and does

```text
teleport login <relay-url> <upload-token>
teleport push <apk> [-m MESSAGE] [--wait]     # --wait: until downloaded on the phone
teleport status [build-id]
```

- **`push`** prints the build id. With `--wait` it follows the phone's status until the build is
  downloaded or has failed, so the agent can say "it's on your phone". Installing is up to me, so
  the CLI doesn't wait for it.
- **Output** is plain text, one line per state change, including how much was transferred
  ("transferred 23 MB of 301 MB").
- **Exit code** is non-zero when the upload fails, including when the relay's caps are hit, and with
  `--wait` when the phone reports a download failure.
- **Held for the budget** is reported but is not a failure: exit 0, with a message saying the build
  is waiting for Wi-Fi or my approval.
- **A lower versionCode** than the installed build gets a warning ([installing](installing.md)).

## Edge cases

- **Connection dropped.** A notification can be delayed, never lost: on every reconnect the phone
  says which build it last saw and the relay sends anything newer.
- **Reboot, network change.** The app reconnects by itself.
- **A download that doesn't verify** is fetched again in full. A corrupted build never reaches the
  installer.
- **Relay caps:** APKs up to 500 MB, 50 uploads a day, the last 10 builds kept.

## Out of scope

- Multiple users or teams, a web UI, release management, Play Store distribution.
- iOS.
- Installing on phones that aren't mine.
- What's in the [inbox](../ideas/inbox.md) for later: the LAN fast path, QR pairing, several devices,
  replies from the phone.

## Done when

*(inferred from the design's goals; not yet agreed as the test)*

- A `teleport push` on the dev machine reaches the phone on mobile data, and the notification
  arrives within seconds.
- The build installs with one tap once Teleport has installed that app before.
- A push with someone else's token, or none, is refused.
- Two consecutive real builds of a real project transfer only what changed, and the saving is
  measured.
- A day on cellular with the app connected has a measured, acceptable battery cost.

## Open questions

- Battery cost of the keep-alive on cellular. Measure it.
- Expected delta saving is a guess (5-30 MB per iteration) until measured.
