# Teleport

Pushes APKs from the dev machine, where an AI agent builds Android apps, to my phone over the
internet, with a notification saying what changed.

`app/` is the Android app (Kotlin). `cli/teleport` is the CLI and server.

Build: `. tools/env.sh` first, then `cd app && ./gradlew assembleDebug` (`installDebug` with the
phone connected).

## Find your way around

Why it exists: [why.md](docs/why.md). Keep to it.

| When you are | Read |
| --- | --- |
| New, or resuming | [Docs overview](docs/README.md), then open [plans](docs/plans/README.md) |
| Hearing a new idea | [Ideas inbox](docs/ideas/README.md) |
| Starting or changing a feature | [Workflow](docs/guides/workflow.md), then its [spec](docs/specs/README.md) |
| Checking a change works | [Verification](docs/guides/verification.md) |
| In another project | [Pushing builds](docs/guides/pushing-builds.md) |
| Writing or changing docs | [Writing docs](docs/guides/writing-docs.md) |
| Making a lasting choice | [Decision records](docs/decisions/README.md) |
| Changing existing code | Its doc in [systems](docs/systems/README.md) |

## How work flows

```text
idea ─► /spec ─► (plan, if several parts change) ─► build ─► /land: systems docs updated
                                    └── /checkpoint when the status hook says it's due
```

- **Ideas** go in the inbox in the human's words. Ask questions once they pause.
- **Small, interruptible chunks.** Each ends working and committed, with the plan's Progress item
  ticked, so work can stop anywhere and resume from the plan.

## Always true

- **The human's requirements:** the phone reaches this machine over Tailscale; no Google, Firebase,
  Cloudflare or anything metered. Delta transfers, with a full download as the fallback. Download
  automatically, install only on my tap. 700 MB a day on metered networks, then ask (+700 MB per allow).
- **Installing:** the PackageInstaller session API, never the deprecated install intent. Any
  confirmation reaches me through a notification: the app is usually in the background.
- **Minimal.** Single user, no databases, no frameworks beyond what the platform needs.
- **CLI:** Python 3 standard library only. Plain-text, line-oriented output: agents parse it.
- **Never commit** secrets or build outputs.
- **Dev machine:** SteamOS, read-only root. Install tools under `~/`; never `sudo pacman`.
- **Intent:** never invent a reason. One you inferred ends in *(inferred)*.
- **Docs move with code:** update a `current` doc in the commit that changes what it describes.
- **Look, don't assume.** A build doesn't verify behaviour. Say what you checked and what you didn't.
- **Debt is allowed.** Log it in [docs/debt.md](docs/debt.md).
