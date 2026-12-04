#!/usr/bin/env bash
# Says whether a checkpoint is due. Never blocks. See docs/guides/workflow.md#when-to-review.
# Usage: status.sh [--quiet]   (--quiet prints only when something needs attention)
set -u
COMMITS_DUE=25
LINES_DUE=3000
root=$(git rev-parse --show-toplevel 2>/dev/null) || exit 0
cd "$root" || exit 0
quiet=${1:-}

last=$(git describe --tags --abbrev=0 --match 'checkpoint/*' 2>/dev/null)
base=${last:-$(git rev-list --max-parents=0 HEAD 2>/dev/null | tail -1)}
[ -n "$base" ] || exit 0
commits=$(git rev-list --count "$base"..HEAD)
lines=$(git diff --shortstat "$base" HEAD -- . ':!docs/ideas' ':!app/gradlew' ':!app/gradlew.bat' | awk '{print $4+$6}')
lines=${lines:-0}

bearing=""
patterns=$(grep -vE '^\s*(#|$)' tools/load-bearing.txt 2>/dev/null)
if [ -n "$patterns" ]; then
  # shellcheck disable=SC2086
  bearing=$(git diff --name-only "$base" HEAD -- $patterns | head -5 | tr '\n' ' ')
fi

implementing=$(grep -l '^status: implementing' docs/plans/*.md 2>/dev/null | grep -v _template | tr '\n' ' ')

msg=()
if [ "$commits" -ge "$COMMITS_DUE" ] || [ "$lines" -ge "$LINES_DUE" ]; then
  msg+=("Checkpoint due: $commits commits and $lines changed lines since ${last:-the start}. Tell the user, and offer /checkpoint at the next natural pause, not mid-task.")
fi
[ -n "$bearing" ] && msg+=("Load-bearing files changed since ${last:-the start}: $bearing. Offer /checkpoint before building more on them.")

if [ "${#msg[@]}" -gt 0 ]; then
  printf '%s\n' "${msg[@]}"
elif [ "$quiet" != "--quiet" ]; then
  echo "Teleport: $commits commits and $lines changed lines since ${last:-the start} (a checkpoint is due at $COMMITS_DUE or $LINES_DUE)."
fi
[ "$quiet" != "--quiet" ] && [ -n "$implementing" ] && echo "Plans in progress: $implementing"
exit 0
