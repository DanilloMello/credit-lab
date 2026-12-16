#!/usr/bin/env bash
# Stop: if Go files changed, build everything and test only the changed packages.
# On failure, hand the last lines back to the agent (exit 2) once; on the second stop, let it go.
input=$(cat)
[ "$(jq -r '.stop_hook_active // false' <<<"$input")" = "true" ] && exit 0

cd "${CLAUDE_PROJECT_DIR:-.}" || exit 0
changed=$(git status --porcelain -- '*.go' | awk '{print $NF}' | while read -r f; do [ -f "$f" ] && echo "$f"; done)
[ -z "$changed" ] && exit 0

packages=$(for f in $changed; do echo "./$(dirname "$f")"; done | sort -u)
# shellcheck disable=SC2086
if out=$( { go build ./... && go test $packages; } 2>&1 ); then
  exit 0
fi
{
  echo "go build/test failed in the changed packages:"
  grep -vE '^(ok|\?) ' <<<"$out" | tail -n 30
  echo "If the failure is in a manual path (test written before the code), just report it."
} >&2
exit 2
