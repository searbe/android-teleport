---
name: checkpoint
description: Milestone review. An architecture review and docs drift check since the last checkpoint, a short fix list agreed with the human, then a refactor and tag. Use when the status hook says one is due, before building on a load-bearing area, at a milestone, or when asked. Never per change. Args: optional paths to narrow the scope.
---

# Checkpoint

Catch what compounds, cheaply: one review pass and one refactor pass.

1. **Scope.** The base is the last `checkpoint/*` tag, or the root commit. Use
   `git log --oneline <base>..HEAD` and `git diff --stat`. Narrow to any paths given.
2. **Review in parallel**, in one message:
   - A `Plan` agent as architect: the range, the scope and any specific worry. Ask for at most seven
     findings ranked by leverage, as a table.
   - A `general-purpose` agent on the sonnet model for docs drift: compare `docs/systems/`,
     `docs/specs/` and `docs/plans/` against the code in the range, as a table.
3. **Triage with the human.** One table ranked by leverage, each with your recommended verdict:
   *fix now*, *log as debt* or *ignore*. Ask them to confirm or change the verdicts in one reply.
4. **Refactor** the *fix now* items as small commits. Anything bigger than a refactor becomes an inbox
   idea or a spec. Add *log as debt* items to `docs/debt.md`; remove rows the refactor paid off.
5. **Lessons.** For each finding that's likely to recur, run `/lesson`.
6. **Close.** Build, run any tests, `python3 tools/check-docs.py`, then `git tag checkpoint/NNN` (the
   next number). Report fixed, deferred and ignored in three lines.
