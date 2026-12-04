#!/usr/bin/env bash
# After a git commit: runs the cheap docs check if docs changed, and says if a checkpoint is due.
# Never blocks, and is silent when all is well.
set -u
input=$(cat)
cmd=$(printf '%s' "$input" | python3 -I -c 'import json,sys; print(json.load(sys.stdin).get("tool_input",{}).get("command",""))' 2>/dev/null)
printf '%s' "$cmd" | grep -qE '(^|[;&|[:space:]])git[[:space:]]+([^;&|]*[[:space:]])?commit([[:space:]]|$)' || exit 0

root=$(git rev-parse --show-toplevel 2>/dev/null) || exit 0
notes=""
if git -C "$root" diff --name-only HEAD~1 HEAD 2>/dev/null | grep -qE '^(docs/|AGENTS.md|\.claude/)'; then
  out=$(python3 -I "$root/tools/check-docs.py" 2>&1) || notes="$out"
fi
status=$(bash "$root/tools/status.sh" --quiet)
notes=$(printf '%s\n%s' "$notes" "$status" | sed '/^$/d')
[ -n "$notes" ] || exit 0
python3 -I -c 'import json,sys; print(json.dumps({"hookSpecificOutput":{"hookEventName":"PostToolUse","additionalContext":sys.argv[1]}}))' "$notes"
