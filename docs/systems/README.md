---
kind: guide
---

# Systems

One `current` doc for each part that exists, saying how it works now: ownership, invariants, flows
that cross files, and gotchas. Never narrate code a reader could read in one file. Each doc lists the
code it describes in `sources`, and is updated in the same commit as that code.

| System | Covers |
| --- | --- |
| [Toolchain](toolchain.md) | The JDK, Android SDK and adb in user space; the app's Gradle build; signing |

Parts that are planned but not built are in [plans](../plans/README.md).
