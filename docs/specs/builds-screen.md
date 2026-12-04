---
kind: spec
status: building
---

# Builds screen

The list of builds in the app, working like a download manager. For me on the phone.

## Why

In the human's words (4 Dec 2026):

- **Grouped.** "group by app name", and "when you click it, it expands to show recent builds".
- **Old builds.** "if it's possible via the patching mechanism, you can install old builds. if not,
  no bother".
- **A download manager.** "make the download manager area work like a download manager: progress
  bar, download speed, pause/resume, multiple connections on bad networks, auto-retry /
  auto-resume".

## What I see and do on the phone

- **It looks cared for.** "I know teleport isn't an app built for fun but can you make it a bit more
  aesthetically pleasing? look at kiln's recent design pass for inspiration" (4 Dec 2026).

- **One row per app,** by its name, with how many builds there are and what the newest is. Tapping
  it shows that app's recent builds; tapping again hides them.
- **Each build** shows what changed, when, and where it is: on the dev machine, on the phone, or
  installed.
- **Tapping a build on the phone** installs it, with the same Install rules as everywhere
  ([installing](installing.md)).
- **Tapping a build that is only on the dev machine** downloads it, then offers to install it. Only
  the parts the phone doesn't already have are downloaded.
- **A download in progress** has a progress bar, how much is done, the speed, and **Pause**. A paused
  download shows **Resume** and carries on from where it stopped. The progress notification has
  Pause too.
- **A bad network** is handled without me: the download uses several connections at once, each
  reconnects by itself when it drops (the screen says "reconnecting"), and a download that stops
  altogether starts again by itself from what it had.

## What the agent sees and does

- A paused build reports `paused`. Like held for the budget, it is not a failure.
- The dev machine keeps the last 5 builds of each app, so those are the ones I can go back to.

## Edge cases

- **An older build has a lower versionCode.** Android refuses it, and the app offers "Uninstall old
  & install", which loses the app's data. A build with the same versionCode installs over the top.
- **A newer build arrives while one is paused.** The newer one downloads; the paused one stays
  paused.
- **A build no longer on the dev machine** is only listed while its APK is still on the phone.

## Out of scope

- Deleting builds from the phone by hand.
- Several downloads at once.

## Done when

*(inferred; not yet agreed as the test)*

- Two apps with several builds each show as two rows that open and close.
- A paused download resumes without fetching again what it already had, give or take 1 MB.
- An older build that is only on the dev machine can be downloaded and installed from the list.
- With the server stopped mid-download and started again, the download finishes without a tap.

## Open questions
