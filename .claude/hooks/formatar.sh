#!/usr/bin/env bash
# PostToolUse: formata o arquivo Go que o agente acabou de escrever. Silencioso.
f=$(jq -r '.tool_input.file_path // empty')
case "$f" in
  *.go) command -v gofmt >/dev/null && gofmt -w "$f" 2>/dev/null ;;
esac
exit 0
