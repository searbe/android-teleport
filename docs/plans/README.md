---
kind: guide
---

# Plans

A plan says how we'll build a spec when several parts must change together. Local changes don't need
one. Keep it to about one screen. Start from [`_template.md`](_template.md).

- **`implementing`:** a living checklist, and where work resumes. Tick each Progress item in the
  commit that completes it, with evidence.
- **`implemented`:** `/land` freezes it. Delete the Components and Progress sections, set
  `frozen_at`, and move lasting facts into a [systems](../systems/README.md) doc or a decision. After
  that it's history, and nobody edits it.
- **`superseded`:** frozen, with a link to whatever replaced it.

| Plan | Status |
| --- | --- |
| [v1](v1.md): the milestones | implementing |
| [Relay protocol](relay-protocol.md): HTTP API, WebSocket messages, storage, security | implementing |
| [Android app](app.md): components, permissions, notifications | implementing |
