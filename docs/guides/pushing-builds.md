---
kind: guide
---

# Pushing builds from another project

For an agent in any Android project on this machine that wants its builds on the human's phone.

```text
teleport path/to/app.apk -m "What changed, in a few plain words" --wait
```

`teleport` is on `PATH` (`~/.local/bin/teleport`). It needs nothing set up: it starts its own server
and finds `aapt2` under `~/Android/Sdk`.

## What happens

1. The command prints one line for the build, then when the phone last checked in.
2. The phone, in work mode, asks every minute. It downloads the build by itself and shows "New build
   ready: <your message>" with an Install button. The human taps Install.
3. With `--wait` the command follows the phone and prints `downloading: …`, then
   `downloaded: transferred 39.0 MB of 352.5 MB`.

## Reading the result

| Output | Exit | Meaning |
| --- | --- | --- |
| `downloaded: …` | 0 | It's on the phone, waiting for the Install tap |
| `paused on the phone …` | 0 | The human paused the download. Say so, don't retry |
| `held_for_budget: …` | 0 | The phone is on mobile data and over its daily budget. It asks the human, or waits for Wi-Fi |
| `waiting: the phone hasn't finished after 5 min …` | 0 | Not there yet. The build stays queued; say so, don't retry |
| `failed: …` | 1 | The phone couldn't download it. The reason is on the line |
| `warning: notifications are off …` | | The human won't see anything until they allow notifications in the Teleport app |
| `… with work mode off …` | | The phone only asks when the Teleport app is opened |
| `warning: not paired …` | | Anyone on the network can fetch builds until the human types the code into the app. Pass it on |

`teleport status` shows the same later. `--timeout SECONDS` changes how long `--wait` gives the phone
(300 by default).

## Rules

- **Push after a build succeeds, not before.** Only the newest build of an app is offered.
- **The message is the notification's title.** Say what the human will notice, in under ten words.
- **Never report a build as installed.** Installing is the human's tap. Say it's on the phone.
- **Sign every build with the same key.** Android refuses an update signed differently, and the fix
  on the phone is to uninstall the app, which loses its data.
- **Don't lower `versionCode`.** The same number as before is fine.
- **Size matters on mobile data.** The first push of an app is downloaded whole. Later ones send only
  the files that changed: a 352 MB Unity build costs about 40 MB. Building for `arm64-v8a` only makes
  both smaller.
