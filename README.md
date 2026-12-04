# Teleport

Gets an Android APK from the computer that built it onto your own phone.

```text
teleport app-debug.apk -m "Dark mode"
```

The phone downloads the build by itself, shows "New build ready: Dark mode", and installs it when you
tap Install. Only the parts of the APK that changed are downloaded: a 352 MB Unity build cost about
40 MB per build in testing.

It was made for working with an AI coding agent away from the desk: the agent builds, runs that one
command, and the build is on the phone.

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
