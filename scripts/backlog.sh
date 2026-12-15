#!/usr/bin/env bash
# The phase backlog in docs/backlog.md, without reading the whole file.
#   scripts/backlog.sh next [n]   the current phase and its next n open items (default 5)
#   scripts/backlog.sh status     done/total per phase
set -euo pipefail
file="$(dirname "$0")/../docs/backlog.md"

case "${1:-next}" in
  next)
    n="${2:-5}"
    awk -v n="$n" '
      /^## Phase/ { phase=$0; next }
      /^- \[ \]/ && phase != "" {
        if (!shown) { print phase; shown=1 }
        print; c++; if (c >= n) exit
      }' "$file"
    ;;
  status)
    awk '
      /^## / { if (p) printf "%-45s %d/%d\n", p, d, t; p=substr($0,4); d=0; t=0; next }
      /^- \[x\]/ { d++; t++ }
      /^- \[ \]/ { t++ }
      END { if (p && t) printf "%-45s %d/%d\n", p, d, t }' "$file"
    ;;
  *) echo "usage: $0 next [n] | status" >&2; exit 2 ;;
esac
