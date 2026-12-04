---
kind: guide
---

# Writing docs

`python3 tools/check-docs.py` enforces front matter, word limits and links. Run it after editing docs.

- **Ask who would miss it.** Prefer deleting to maintaining. Git keeps history.
- **Say what the code can't:** intent, rules, flows that cross files, gotchas and reasons. Leave out
  what one file of code already shows.
- **One home for each fact.** Link to it rather than repeating it.
- **Short, plain sentences**, bold leads on bullets, what most readers need first.
- **No status labels or dates** beyond the `status` field. Git has the history.
- **Never invent a reason.** Use the human's words. A reason you inferred ends in *(inferred)*.
- **Check behaviour, not just values.** When you edit a doc, confirm what it says against the code.
  Cutting is safe. Rewording needs checking.

## Limits and front matter

Limits save context: the more often a file loads, the tighter its limit. The shared style guide is
`~/Projects/agent-instructions/writing-style/`.

| Doc | `kind` | Word limit |
| --- | --- | --- |
| Skill `description` line (loads every session) | | 60 |
| `AGENTS.md`, root `CLAUDE.md` | | 400 |
| Folder `CLAUDE.md` | | 200 |
| Skill body | | 600 |
| Spec | `spec` (`status: proposed / building / shipped / dropped`) | 1,000 |
| Plan | `plan` (`status: implementing / implemented / superseded`, `spec`, `sources`, `frozen_at`) | 800 |
| Systems doc | `current` (`sources: [paths]`) | 1,000 |
| Decision | `decision` | 600 |
| Guide | `guide` | 1,000 |
| Inbox | `inbox` | none |

Limits are almost hard: never make content worse to fit one. Cut, then split by subject. Exceed a
limit only when content can't fit without losing meaning, and tell the human so the limit can be
reconsidered. Details: `~/Projects/agent-instructions/writing-style/word-limits.md`.

## When code and a doc disagree

| Kind | Meaning | Action |
| --- | --- | --- |
| `current` | The doc is stale | Fix the doc |
| `spec` | A bug, or intent changed | Ask the human. Never edit a spec just to match the code |
| `decision` | The decision may have changed | Write a new record that supersedes it |
| Frozen `plan` | History | Leave it alone |
