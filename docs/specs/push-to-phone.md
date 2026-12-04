---
kind: spec
status: building
---

# Push a build to the phone

One command on the dev machine gets an APK onto my phone. The phone reaches the dev machine over
Tailscale, downloads new builds by itself and asks whether to install them. For me, away from my
desk, and for the agent that built the app.

## Why

- **The loop.** Agent finishes → APK on my phone → I'm using it, with as few taps and as little
  setup per project as possible ([why](../why.md)).
- **One command.** "on this machine 'teleport foo.apk' or similar is all that is needed to get an apk
  on a device".
- **Tailscale makes the phone local.** "mobile device on local network thanks to tailscale", so it
  "checks in with teleport server on local network".
- **Download without a tap, install with one.** "it should DOWNLOAD without a tap but prompt to
  install, and notify when one is downloading".
- **Small downloads.** "ideally we use smart patching to decrease dl size"
  ([0004](../decisions/0004-chunked-delta-transfer.md)).
- **Polling only while I'm working.** "when mobile device is in work mode it pings every 60 maybe
  120 secs".

## What I see and do on the phone

One-time setup:

1. Tailscale is on the phone and the dev machine, in the same tailnet.
2. Build the Teleport app and sideload it once, over USB. After that Teleport can update itself: it
   is just another APK.
3. On the dev machine, `teleport code` prints a pairing code. In the app, enter the dev machine's
   Tailscale name or address, and that code. The app walks through each prerequisite with a
   green tick and a link to the right settings screen: notifications, "Install unknown apps" for
   Teleport, server reachable.

Work mode:

- **A switch** for work mode: a tile in the pull-down tray, and the same switch in the app.
- **On:** the phone asks the server for a new build every 60 seconds. Android requires a permanent
  notification while it does; it says work mode is on.
- **Off:** no polling. Opening the app, or its "check now" button, asks once.

Each build:

- **It downloads by itself,** with a notification saying it is downloading and how far along it is,
  subject to the [cellular budget](cellular-budget.md).
- **"New build ready: <what changed>"** with **Install** and **Later**. Nothing installs before I tap
  Install ([installing](installing.md)). Afterwards: "Installed - tap to open".
- **Only the newest build of an app matters.** An older one that hasn't downloaded yet is cancelled.

The app's screen shows the setup checklist, whether the server is reachable, recent builds and the
data budget setting.

## What the agent sees and does

```text
teleport <apk> [-m MESSAGE] [--wait]     # --wait: until downloaded on the phone
teleport status [build-id]
```

- **`teleport foo.apk`** is all it takes. It hands the build to the Teleport server on this machine
  and prints the build id. `-m` says what changed, for the notification.
- **`--wait`** follows the phone's status until the build is downloaded or has failed, so the agent
  can say "it's on your phone". Installing is up to me, so the CLI doesn't wait for it.
- **The phone may not be listening.** If work mode is off, or the phone hasn't checked in recently,
  the CLI says so: the build waits until the phone next asks.
- **Output** is plain text, one line per state change, including how much was transferred
  ("transferred 23 MB of 301 MB").
- **Exit code** is non-zero when the build can't be handed to the server, and with `--wait` when the
  phone reports a download failure. Held for the data budget is reported but is not a failure.
- **A lower versionCode** than the last build of that app gets a warning ([installing](installing.md)).

## Edge cases

- **Tailscale is off on the phone, or the dev machine is asleep.** The phone can't reach the server.
  The app says which, and tries again at the next poll. Nothing is lost: the build is there when the
  phone next gets through.
- **Several builds while the phone was away.** It fetches only the newest of each app.
- **A download that doesn't verify** is fetched again in full. A corrupted build never reaches the
  installer.
- **Reboot.** Work mode stays as it was left *(inferred)*.

## Out of scope

- A server on the public internet. The phone reaches the server only over Tailscale.
- Multiple users or teams, a web UI, release management, Play Store distribution.
- iOS.
- What's in the [inbox](../ideas/inbox.md) for later: several devices, replies from the phone.

## Done when

*(inferred; not yet agreed as the test)*

- With work mode on and the phone on mobile data, `teleport foo.apk` on the dev machine leads to a
  "downloading" notification within about a poll interval, then the install prompt.
- Nothing installs without the Install tap.
- With work mode off, the phone makes no requests until the app is opened.
- Two consecutive real builds of a real project transfer only what changed, and the saving is
  measured.
- A working day with work mode on has a measured, acceptable battery cost.

## Settled without the human

"write the spec but then just build it" (4 Dec 2026), so these are the agent's recommendations, taken
as they stood. Change any of them here first.

- **The work mode control** is a quick-settings tile (the pull-down tray) and the same switch in the
  app. No home widget yet.
- **The poll interval** is 60 seconds.
- **The server starts itself.** `teleport foo.apk` starts it if it isn't running, so there is nothing
  to install on the dev machine.
- **Anything in my tailnet may talk to the server** until the phone is paired; after that only a
  phone with the pairing code ([0007](../decisions/0007-pairing-code.md)).
- **Work mode stays on until I switch it off.**

## Open questions

- Battery cost of work mode over a working day. Measure it.
- How well polling survives the screen being off for a long time. Only the real phone can say.
