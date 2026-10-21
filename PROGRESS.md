# Progress Log

Newest entries at the top. Each entry: date, milestone (see docs/DESIGN.md §10), what was done,
what's next. Work is done in small, committed chunks so it can be interrupted at any point;
"Next" always says exactly where to resume.

## Current state
- **Milestone:** 0 — Toolchain
- **Next:** install JDK + Android SDK in user space, write `env.sh`, build an empty app.

---

## 2026-10-21 — Design
- Wrote `docs/DESIGN.md` (v0.2) and `CLAUDE.md` with the owner.
- Key decisions: VPS relay (no Google/Cloudflare), phone holds a WebSocket in a foreground service,
  chunked delta transfer for ~300 MB APKs, auto-download + install-on-tap, 700 MB/day cellular budget.
- Initialised git repo.
