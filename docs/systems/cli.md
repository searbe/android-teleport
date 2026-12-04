---
kind: current
sources: [cli/teleport, tests/test_cli.py]
---

# CLI and server

`cli/teleport` is both: one Python file, standard library only. `teleport <apk>` writes a build into
the store; `teleport serve` serves the store to the phone. They share nothing but the folder.

## The store

`~/.local/share/teleport/`, or `$TELEPORT_HOME`.

| Path | What |
| --- | --- |
| `builds/<id>/app.apk` | The APK, whole |
| `builds/<id>/build.json` | The manifest: package, versionCode, label, message, whole-file SHA-256, and the chunks as `[sha256, length]` in order |
| `builds/<id>/status.json` | The last thing the phone reported |
| `phone.json` | When the phone last asked for `/latest` |
| `server.log` | The server's output when the CLI started it |

- **A build appears all at once:** it is written to a hidden folder and renamed.
- **The last 5 builds per package are kept,** and the phone can go back to any of them.
- **Builds are ordered by their `created` time,** not by id.

## What the server answers

| Request | Answer |
| --- | --- |
| `GET /latest` | `builds`: the newest build of each package, without chunks. `all`: every build in the store. Also records that the phone asked, and what it said about itself (`?notifications=0&work_mode=1`), so the CLI can warn |
| `GET /builds/<id>/manifest` | `build.json` |
| `GET /builds/<id>/apk` | The APK. Honours one `Range: bytes=a-b` |
| `POST /builds/<id>/status` | Takes `{state, bytes, total, error}` |
| `GET /health` | The server's pid and store, so the CLI can tell it is the right one |

States are `downloading`, `paused`, `held_for_budget`, `downloaded`, `installed` and `failed`.

## Rules

- **Only this machine can push.** The server has no way to take a build: no upload, replace or
  delete. A build arrives only by `teleport <apk>` writing into the store, which only this user can
  write to. Keep it that way: don't add a request that changes a build. The human asked for this on
  4 Dec 2026: "only localhost / this PC can push builds".
- **What the network can change** is a build's `status.json` and `phone.json`, which is how the
  phone reports. Once paired, only a sender with the code can.

## Gotchas

- **The server starts itself.** `teleport <apk>` starts a detached `teleport serve` when
  `/health` doesn't answer. Nothing restarts it after a reboot until the next push.
- **It listens on `127.0.0.1` and the Tailscale address,** if `tailscale ip -4` gives one when it
  starts. `TELEPORT_HOST`, or a `hosts` file in the store with one address per line, adds more: the
  home network's address is there so the phone can connect by local IP. Tailscale in user space delivers to `127.0.0.1`.
- **`TELEPORT_SLOW=150`** makes the server send APKs at about 150 kB/s per connection, to test pause,
  resume and retry.
- **Pairing** ([0007](../decisions/0007-pairing-code.md)): `allowed()` guards every request but
  `/health`. The store's `code` and `paired` files are the whole state.
- **`installed` and `failed` carry no byte count,** so the server keeps the count from the status
  before.
- **`--wait` never hangs:** after `--timeout` seconds (300) it says the phone hasn't finished and
  exits 0. Only a `failed` from the phone exits 1.
- **`aapt2` reads the package and versionCode.** It is found on `PATH`, then under `$ANDROID_HOME`,
  then `~/Android/Sdk`. `--package` and `--version-code` skip it.
- **Chunk boundaries** are in `cut_points` ([0006](../decisions/0006-chunks-from-the-zip.md)). No
  chunk is longer than 1 MB; the app refuses a manifest with one over 16 MB.

`teleport` is on `PATH` through a link at `~/.local/bin/teleport`.
