---
name: lesson
description: Put a lesson (a checkpoint finding, a bug, a correction from the human, a mistake an agent repeated) in the smallest place in Teleport that stops it recurring. Use when the human corrects a repeated mistake, or after a checkpoint.
---

# Lesson

Pick the smallest destination that prevents a recurrence, and propose it before writing it:

| Lesson | Destination |
| --- | --- |
| An invariant the code can check | A test, or a check in `tools/` |
| A gotcha in one part | Its `docs/systems/` doc |
| A rule for all work | `AGENTS.md`, only if an agent would get it wrong before knowing to look it up. Otherwise the relevant guide |
| How a skill or hook behaves | Its file in `.claude/` |
| A choice with a rejected alternative | A new decision record |
| A one-off | Nowhere. Say so |

Keep within word limits: to make room, cut something rather than grow the doc. Run
`python3 tools/check-docs.py`.
