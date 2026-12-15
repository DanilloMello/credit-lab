#!/usr/bin/env bash
# Vertical slices in docs/slices/.
#   scripts/slice.sh new <short-name>   create NNN-name.md from the template
#   scripts/slice.sh list               number, status and goal of each slice
set -euo pipefail
cd "$(dirname "$0")/../docs/slices"

case "${1:-list}" in
  new)
    name="${2:?give a name, e.g. return-file}"
    last=$(ls [0-9][0-9][0-9]-*.md 2>/dev/null | tail -n 1 | cut -c1-3 || true)
    n=$(printf '%03d' $((10#${last:-0} + 1)))
    file="$n-$name.md"
    sed "s/{{N}}/$n/; s/{{NAME}}/$name/" _template.md > "$file"
    echo "docs/slices/$file"
    ;;
  list)
    for f in [0-9][0-9][0-9]-*.md; do
      [ -e "$f" ] || { echo "no slices yet"; exit 0; }
      status=$(grep -m1 '^\*\*Status:\*\*' "$f" | sed 's/\*\*Status:\*\* *//')
      goal=$(awk '/^## Goal/{getline; while($0==""){getline}; print; exit}' "$f")
      printf '%s  [%s]  %s\n' "${f%.md}" "$status" "$goal"
    done
    ;;
  *) echo "usage: $0 new <name> | list" >&2; exit 2 ;;
esac
