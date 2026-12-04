# Teleport

Gets an Android APK from the computer that built it onto your own phone.

```text
teleport app-debug.apk -m "Dark mode"
```

The phone downloads the build by itself, shows "New build ready: Dark mode", and installs it when you
tap Install.

**It sends a patch, not the whole APK.** The phone keeps the last builds of each app and downloads
only the parts that changed, so a new build of a large app costs a fraction of its size.

It was made for working with an AI coding agent away from the desk: the agent builds, runs that one
command, and the build is on the phone.

## How much it saves

Measured on consecutive real builds, with `tools/measure-delta.py`:

| App | APK size | Downloaded per new build | Saved |
| --- | --- | --- | --- |
| A Unity game | 352 MB | 39 to 78 MB | 78% to 89% |
| A Kotlin app | 121 MB | 22 to 56 MB | 54% to 82% |

Ten builds of the Unity game in a day is about 3.5 GB sent whole, and about 0.4 to 0.8 GB as
patches. On mobile data that is the difference between using it and not.

How it works: an APK is a zip, and most files inside don't change between builds. Teleport cuts the
APK along its files into pieces named by their SHA-256. The phone works out which pieces it already
has, fetches the rest, rebuilds the APK and checks it against the original's hash before offering to
install. The first build of an app is downloaded whole.

What it can't shrink: a file that changed is sent again in full. In the Unity game that is the
compiled game code, about 32 MB per build.

Downloads use four connections, resume where they stopped, and can be paused. A daily mobile-data
budget (700 MB by default) holds a download that would go over it and asks first.

## What it is

- **`cli/teleport`:** one Python 3 file, standard library only. It is the command and the server.
- **`app/`:** the Android app (Kotlin, no libraries, Android 14 or later).

There is no cloud service. The phone talks to your computer directly, over your home network or
[Tailscale](https://tailscale.com).

## Start

1. Put `cli/teleport` on your `PATH`. It needs `aapt2` from the Android SDK to read an APK's package.
2. Build the app and install it once by hand: `cd app && ./gradlew installDebug`.
3. Run `teleport code` on the computer. In the app, enter the computer's address and that code.
4. Turn on work mode in the app, and push a build: `teleport some.apk -m "What changed"`.

The server listens on `127.0.0.1` and the computer's Tailscale address. To add another address, such
as the one on your home network, put it in `~/.local/share/teleport/hosts`.

## Limits

- One user, one phone.
- Builds must be signed with the same key each time, or Android refuses the update.
- Traffic is plain HTTP, meant for a home network or Tailscale. Don't expose the server to the
  internet.
- The app has no automated tests; see `docs/debt.md` for what was knowingly cut.

How it works and why is in [`docs/`](docs/README.md). Agents in other projects should read
[`docs/guides/pushing-builds.md`](docs/guides/pushing-builds.md).
