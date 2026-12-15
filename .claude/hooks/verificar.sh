#!/usr/bin/env bash
# Stop: se há arquivos Go alterados, compila tudo e testa só os pacotes alterados.
# Falhou: devolve as últimas linhas ao agente (exit 2) uma vez; na segunda parada, libera.
entrada=$(cat)
[ "$(jq -r '.stop_hook_active // false' <<<"$entrada")" = "true" ] && exit 0

cd "${CLAUDE_PROJECT_DIR:-.}" || exit 0
alterados=$(git status --porcelain -- '*.go' | awk '{print $NF}' | while read -r f; do [ -f "$f" ] && echo "$f"; done)
[ -z "$alterados" ] && exit 0

pacotes=$(for f in $alterados; do echo "./$(dirname "$f")"; done | sort -u)
# shellcheck disable=SC2086
if saida=$( { go build ./... && go test $pacotes; } 2>&1 ); then
  exit 0
fi
{
  echo "go build/test falhou nos pacotes alterados:"
  grep -vE '^(ok|\?) ' <<<"$saida" | tail -n 30
  echo "Se a falha está numa pasta manual (teste escrito antes do código), só relate."
} >&2
exit 2
