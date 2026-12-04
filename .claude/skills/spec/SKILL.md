---
name: spec
description: Turn ideas from the inbox, or a new request, into a spec (and a plan if several parts change together) by asking the human a few sharp questions before code. Use when the human wants to add or change behaviour and there's no spec yet. Skip for bug fixes, refactors, or when they say they're exploring.
---

# Spec

Tell the human in one line that you're writing the spec first, and that they can say "skip".

1. **Read** the relevant inbox ideas, specs, decisions, plans and
   [systems docs](../../../docs/systems/README.md). Don't ask what you can find out yourself.
2. **Ask** three or four questions at a time, most important first, each with your recommendation.
   Cover what the human sees and does on the phone, what the agent sees at the CLI, edge cases,
   what's out of scope, and "done when". Usually one round is enough, never more than two. If the
   idea looks wrong, say so.
3. **Write** `docs/specs/<feature>.md` from the template, using their words for reasons. Remove the
   ideas you used from the inbox and add a pointer line there. Add it to the specs table.
4. **Plan** only if several parts must change together: `docs/plans/<feature>.md` from its template,
   about one screen, with a Progress checklist. Add it to the plans table. If it touches a path in
   `tools/load-bearing.txt`, offer a `Plan` agent review of it first.
5. **One yes,** then set the spec to `building` and start. Run `python3 tools/check-docs.py`.
