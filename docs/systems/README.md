---
kind: guide
---

# Systems

One `current` doc for each part that exists, saying how it works now: ownership, invariants, flows
that cross files, and gotchas. Never narrate code a reader could read in one file. Each doc lists the
code it describes in `sources`, and is updated in the same commit as that code.

| System | Covers |
| --- | --- |
| [CLI and server](cli.md) | `cli/teleport`: the store, what the server answers, starting itself |
| [Android app](app.md) | Work mode, checks, downloads, installing, notifications |
| [Toolchain](toolchain.md) | The JDK, Android SDK and adb in user space; the app's Gradle build; signing; the emulator |
