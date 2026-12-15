#!/usr/bin/env bash
# PostToolUse: gofmt the Go file the agent just wrote. Silent.
f=$(jq -r '.tool_input.file_path // empty')
case "$f" in
  *.go) command -v gofmt >/dev/null && gofmt -w "$f" 2>/dev/null ;;
esac
exit 0
