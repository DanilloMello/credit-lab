#!/usr/bin/env bash
# PreToolUse: impede o agente de escrever nas pastas de .claude/manual-paths.
# Cobre Edit/Write/MultiEdit pelo caminho do arquivo e, no Bash, comandos que escrevem
# (sed -i, >, tee, mv, cp, rm) citando uma pasta manual.
raiz="${CLAUDE_PROJECT_DIR:-$(pwd)}"
lista="$raiz/.claude/manual-paths"
[ -f "$lista" ] || exit 0

entrada=$(cat)
ferramenta=$(jq -r '.tool_name // empty' <<<"$entrada")

bloquear() {
  echo "Pasta manual ($1): o Danillo escreve à mão. Explique a mudança em texto, com os casos de teste sugeridos." >&2
  exit 2
}

padroes=$(grep -vE '^\s*(#|$)' "$lista")

case "$ferramenta" in
  Edit|Write|MultiEdit|NotebookEdit)
    arquivo=$(jq -r '.tool_input.file_path // .tool_input.notebook_path // empty' <<<"$entrada")
    arquivo="${arquivo//\\//}"
    rel="${arquivo#"${raiz//\\//}"/}"
    while IFS= read -r p; do
      # shellcheck disable=SC2254
      case "$rel" in $p) bloquear "$p" ;; esac
    done <<<"$padroes"
    ;;
  Bash)
    cmd=$(jq -r '.tool_input.command // empty' <<<"$entrada")
    grep -qE '(sed -i|>|\btee\b|\bmv\b|\bcp\b|\brm\b|gofmt -w)' <<<"$cmd" || exit 0
    while IFS= read -r p; do
      fixo="${p//\*/}"           # parte fixa do padrão, ex.: app/internal/catalogue/ ou /dominio/
      [ -n "$fixo" ] && [[ "$cmd" == *"$fixo"* ]] && bloquear "$p"
    done <<<"$padroes"
    ;;
esac
exit 0
