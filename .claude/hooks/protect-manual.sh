#!/usr/bin/env bash
# PreToolUse: blocks the agent from writing to the paths in .claude/manual-paths.
# Covers Edit/Write/MultiEdit by file path and, for Bash, writing commands
# (sed -i, >, tee, mv, cp, rm) that mention a manual path.
root="${CLAUDE_PROJECT_DIR:-$(pwd)}"
list="$root/.claude/manual-paths"
[ -f "$list" ] || exit 0

input=$(cat)
tool=$(jq -r '.tool_name // empty' <<<"$input")

block() {
  echo "Manual path ($1): Danillo writes this by hand. Explain the change in text, with suggested test cases." >&2
  exit 2
}

patterns=$(grep -vE '^\s*(#|$)' "$list")

case "$tool" in
  Edit|Write|MultiEdit|NotebookEdit)
    file=$(jq -r '.tool_input.file_path // .tool_input.notebook_path // empty' <<<"$input")
    file="${file//\\//}"
    rel="${file#"${root//\\//}"/}"
    while IFS= read -r p; do
      # shellcheck disable=SC2254
      case "$rel" in $p) block "$p" ;; esac
    done <<<"$patterns"
    ;;
  Bash)
    cmd=$(jq -r '.tool_input.command // empty' <<<"$input")
    grep -qE '(sed -i|>|\btee\b|\bmv\b|\bcp\b|\brm\b|gofmt -w)' <<<"$cmd" || exit 0
    while IFS= read -r p; do
      fixed="${p//\*/}"           # fixed part of the pattern, e.g. app/internal/catalogue/ or /domain/
      [ -n "$fixed" ] && [[ "$cmd" == *"$fixed"* ]] && block "$p"
    done <<<"$patterns"
    ;;
esac
exit 0
