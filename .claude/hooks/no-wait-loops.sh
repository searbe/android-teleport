#!/usr/bin/env bash
# PreToolUse(Bash): refuse shell loops that wait on pgrep/pkill. `pgrep -f` matches the waiting
# shell's own command line (and other agents' runs), so such loops never end and pile up.
cmd=$(jq -r '.tool_input.command // ""')
# Also any polling loop (`until/while …; do sleep`) not wrapped in `timeout`: a grep for a log line
# that never comes spins just as long.
if printf '%s' "$cmd" | grep -Eq '\b(until|while)[[:space:]]+(![[:space:]]*)?p(grep|kill)\b[^;]*;[[:space:]]*do\b' ||
   { printf '%s' "$cmd" | grep -Eq '\b(until|while)\b[^;]*;[[:space:]]*do[[:space:]]+sleep\b' &&
     ! printf '%s' "$cmd" | grep -Eq '(^|[;&|[:space:]])timeout[[:space:]]+[0-9]'; }; then
  jq -n '{hookSpecificOutput:{hookEventName:"PreToolUse",permissionDecision:"deny",permissionDecisionReason:"Blocked: polling wait loops pile up and never end (pgrep -f matches its own shell and other agents'"'"' runs; a log line may never come). Run the long command with run_in_background and wait for its completion notification, run it in the foreground with a timeout, or wrap the loop in `timeout <seconds>`."}}'
fi
exit 0
