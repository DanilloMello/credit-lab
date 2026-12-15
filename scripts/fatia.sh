#!/usr/bin/env bash
# Fatias verticais em docs/fatias/.
#   scripts/fatia.sh nova <nome-curto>   cria NNN-nome.md a partir do modelo
#   scripts/fatia.sh lista               número, estado e objetivo de cada fatia
set -euo pipefail
cd "$(dirname "$0")/../docs/fatias"

case "${1:-lista}" in
  nova)
    nome="${2:?informe o nome, ex.: carga-retorno}"
    ultimo=$(ls [0-9][0-9][0-9]-*.md 2>/dev/null | tail -n 1 | cut -c1-3)
    n=$(printf '%03d' $((10#${ultimo:-0} + 1)))
    arq="$n-$nome.md"
    sed "s/{{N}}/$n/; s/{{NOME}}/$nome/" _modelo.md > "$arq"
    echo "docs/fatias/$arq"
    ;;
  lista)
    for f in [0-9][0-9][0-9]-*.md; do
      [ -e "$f" ] || { echo "nenhuma fatia"; exit 0; }
      estado=$(grep -m1 '^\*\*Estado:\*\*' "$f" | sed 's/\*\*Estado:\*\* *//')
      objetivo=$(awk '/^## Objetivo/{getline; while($0==""){getline}; print; exit}' "$f")
      printf '%s  [%s]  %s\n' "${f%.md}" "$estado" "$objetivo"
    done
    ;;
  *) echo "uso: $0 nova <nome> | lista" >&2; exit 2 ;;
esac
