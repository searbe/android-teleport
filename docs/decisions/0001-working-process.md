---
kind: decision
---

# 0001. The working process is Kiln's, in the lighter form Little Vehicle Steal uses

## Context

Teleport started with one design document, a progress log and a `CLAUDE.md`. On 4 Dec 2026 the human
asked to "copy the working process from" `pctheftauto` (Little Vehicle Steal), `kiln` and `dictate`.

## Decision

1. **Kiln's docs flow.** Idea → spec → plan → systems docs, with decisions, debt, word limits, front
   matter and `tools/check-docs.py`. `AGENTS.md` loads every session; `CLAUDE.md` only imports it.
2. **No per-change reviews.** `/checkpoint` runs when `tools/status.sh` says it's due, before
   building on a load-bearing area, at a milestone, or on request.
3. **Skills:** `/spec`, `/land`, `/checkpoint` and `/lesson`.
4. **Hooks:** the status line at session start, the docs check and checkpoint nudge after a commit,
   and Little Vehicle Steal's block on untimed wait loops.
5. **From Dictate:** its commit message shape, and its rule that tests test behaviour
   ([workflow](../guides/workflow.md#commits), [verification](../guides/verification.md)). Dictate
   has no process files of its own to copy.
6. **The design document was split** into `why.md`, three specs, three plans, three decisions and the
   inbox. The progress log became the Progress list in the [v1 plan](../plans/v1.md).
7. **Kept from Teleport's first process:** every chunk of work ends working and committed, so work
   can stop at any point.

## Consequences

- Where work resumes is the first unticked Progress item, not a dated log entry.
- The three plans describe parts that aren't built yet. They freeze as each part lands.

## Alternatives considered

- **Kiln's full set** (a compiled wiki, its own agent definitions): left out. Teleport is three small
  parts, and Little Vehicle Steal runs the same process without them. *(the agent's call)*
- **Little Vehicle Steal's "commit only when asked":** not taken, because Teleport's rule that each
  chunk is committed was already the human's.
