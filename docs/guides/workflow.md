---
kind: guide
---

# Workflow

A solo project: one human and their agents. Short loops, low token cost, quality from well-timed
reviews rather than constant ones. Copied from Kiln and Little Vehicle Steal
([0001](../decisions/0001-working-process.md)).

## The loop

1. **Capture.** Ideas go into the [inbox](../ideas/README.md) in the human's words.
2. **`/spec`.** A few sharp questions, then the spec; a plan only if several parts change together.
   One "yes", then build. For a quick experiment, build first and spec it if we keep it.
3. **Build.** Small commits on a branch, ticking the plan's Progress items as you go. Each commit
   leaves things working, so work can stop at any point and resume from the plan. Run the cheap
   checks ([verification](verification.md)) and nothing else. No reviewer agents.
4. **`/land`.** Update systems docs and decisions, mark the spec, freeze the plan, merge to `main`.
5. **`/checkpoint`** when it's due: review, refactor, tag.

## When to review

Reviews are expensive and interrupt flow. They pay off when a mistake would otherwise compound, so
they're tied to moments, not to commits.

| Moment | What runs |
| --- | --- |
| Every commit | The build or tests for what changed, `check-docs.py`. The status hook says if a checkpoint is due |
| Checkpoint due: ≥25 commits or ≥3,000 changed lines since the last `checkpoint/*` tag | `/checkpoint` |
| Before building on a load-bearing area (`tools/load-bearing.txt`) | `/checkpoint`, scoped to it |
| Before a milestone | `/checkpoint` |
| The human asks | Whatever they asked for |

The thresholds are Kiln's guesses. Tune them in `tools/status.sh`.

A checkpoint returns **at most seven findings, ranked by leverage**, each marked *fix now*, *log as
debt* or *ignore*. Anything bigger than a refactor becomes a spec.

## Commits

One commit per feature group. The subject says what changed for the person using it. The body is
terse bullets naming files, then `See: <paths>` and one plain `Testing:` line that gives the result
and says what wasn't tried. Full style: `~/Projects/agent-instructions/writing-style/pull-requests.md`.

## Cost

- **Main session builds.** Delegate only independent, well-specified work, or searches whose file
  dumps you don't need to keep.
- **Cheapest capable model** for a delegated job.
- **Short briefs, short reports.** Give agents paths, not pasted file contents.
- **Batch questions** to the human, three or four at a time, each with a recommendation.

## Running agents

Learned on Little Vehicle Steal:

- **One focused change per agent, time-boxed to about 30 minutes.** Commit in stages; report anything
  unfinished as not done rather than keep polishing.
- **Two agents at most at once,** in different files.
- **Check on agents by evidence** (commits, files changed), not assumption.
- **No polling loops.** A hook blocks `until`/`while … sleep` loops without a `timeout`
  ([no-wait-loops.sh](../../.claude/hooks/no-wait-loops.sh)): run long commands in the background
  and wait for the notice.
