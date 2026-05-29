#!/usr/bin/env bash
# HappyJumping harness: TDD advisory.
# Fires after Edit/Write. If a pure-logic file under core/ (main, not test) was
# changed, remind the agent that a failing test must exist first. Non-blocking.
set -euo pipefail

input="$(cat)"
# Extract the edited file path from the tool input JSON (best-effort, no jq dep).
path="$(printf '%s' "$input" | sed -n 's/.*"file_path"[[:space:]]*:[[:space:]]*"\([^"]*\)".*/\1/p' | head -1)"

case "$path" in
  *"/core/"*.kt)
    # Skip test files themselves.
    case "$path" in
      */src/test/*|*Test.kt) exit 0 ;;
    esac
    cat <<'JSON'
{"hookSpecificOutput":{"hookEventName":"PostToolUse","additionalContext":"TDD reminder (HappyJumping harness): you edited pure core/ logic. Confirm a failing unit test in app/src/test/ was written FIRST and that ./gradlew testDebugUnitTest is green before claiming done. See AGENTS.md."}}
JSON
    ;;
esac
exit 0
