#!/usr/bin/env bash
# Verificação enxuta: só imprime o que falhou.
#   scripts/check.sh        Go (vet + test)
#   scripts/check.sh kt     Kotlin (gradle test)
#   scripts/check.sh all    os dois
set -uo pipefail
cd "$(dirname "$0")/.."
alvo="${1:-go}"
status=0

go_check() {
  local out
  if ! out=$(go vet ./... 2>&1); then echo "$out" | tail -n 30; status=1; return; fi
  if ! out=$(go test ./... 2>&1); then
    echo "$out" | grep -vE '^(ok|\?) ' | tail -n 40; status=1; return
  fi
  echo "go: ok"
}

kt_check() {
  local out
  if ! out=$(cd app/batch && ./gradlew test -q --console=plain 2>&1); then
    echo "$out" | grep -E -A4 'What went wrong|FAILED|Exception|^e: ' | grep -v '^--$' | head -n 40; status=1; return
  fi
  echo "kt: ok"
}

case "$alvo" in
  go) go_check ;;
  kt) kt_check ;;
  all) go_check; kt_check ;;
  *) echo "uso: $0 [go|kt|all]" >&2; exit 2 ;;
esac
exit $status
