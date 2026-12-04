---
kind: guide
---

# Docs

Start with [why Teleport exists](why.md).

These docs hold what the code can't tell you: what a feature is for, why it's built this way, and
which rules must hold. The code is the authority for what exists.

## The flow

| Stage | Kind | Where | Status |
| --- | --- | --- | --- |
| Idea | `inbox` | [`ideas/`](ideas/README.md) | Raw, in the human's words. Removed once it becomes a spec |
| Spec | `spec` | [`specs/`](specs/README.md) | `proposed` → `building` → `shipped` or `dropped` |
| Plan | `plan` | [`plans/`](plans/README.md) | `implementing` → `implemented` (frozen) or `superseded` |
| Implemented | `current` | [`systems/`](systems/README.md) | Updated in the same commit as its code |

Alongside them: [`decisions/`](decisions/README.md) (why we chose X over Y), [`guides/`](guides/)
(how we work), and [`debt.md`](debt.md) (what we knowingly cut).

A small change goes straight from spec to code. A plan is for work where several parts must change
together.

`python3 tools/check-docs.py` checks front matter, word limits and links.
