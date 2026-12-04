---
name: land
description: Finish a feature once it works. Verifies it, updates systems docs and decisions, marks the spec shipped, freezes any plan, commits and merges to main. Use when the human says a feature is done, or when every Progress item in a plan is ticked.
---

# Land

1. **Verify** as [verification](../../../docs/guides/verification.md) says for what changed. Say
   plainly what you checked, on the phone or otherwise, and what you didn't. Don't land on a failing
   build or test unless the human agrees.
2. **Docs.** Update the `current` systems docs the change made wrong, or add one for a part that now
   exists. Add a decision record for any lasting choice. Log knowingly-cut corners in
   `docs/debt.md`. Pass any spec contradictions to the human rather than editing the spec to match.
3. **Spec and plan.** Spec to `shipped` (or keep `building` if parts are left). Plan to `implemented`
   with `frozen_at: <commit>`, its Components and Progress sections deleted and lasting facts moved
   to systems docs. Update both tables.
4. **Load-bearing?** If the feature made something other work builds on (the chunk format, the relay
   protocol), offer to add its paths to `tools/load-bearing.txt`.
5. **Commit** docs and code together, after `python3 tools/check-docs.py`. If you worked on a
   branch, merge it into `main`.
6. **Report** in three lines: what shipped, what's left, and whether a checkpoint is due
   (`bash tools/status.sh`).
