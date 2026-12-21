#!/usr/bin/env bash
# Keeps README.md and README.pt-BR.md in step with the repository.
#   scripts/readme.sh sync    rewrites what is derived: roadmap status and status badge
#                             (docs/backlog.md), ADR table (docs/adr/), version badges
#   scripts/readme.sh check   fails on a broken relative link or when the two
#                             languages no longer have the same structure
# CI runs check on every PR, and sync after every merge to master (.github/workflows/readme.yml).
set -euo pipefail
cd "$(dirname "$0")/.."

# "<phase> <done> <total>" per phase of the backlog.
phases() {
  awk '
    function flush() { if (p != "") print p, d, t }
    /^## /      { flush(); p = ""; d = t = 0; if ($2 == "Phase") p = $3 }
    /^- \[x\]/  { d++; t++ }
    /^- \[ \]/  { t++ }
    END         { flush() }' docs/backlog.md
}

# "<number>|<path>|<status word>|<title>" per ADR. The status word is always read from
# the English file, which is canonical.
adrs() {
  local lang="$1" en n f status title
  for en in docs/adr/[0-9]*.md; do
    n=$(basename "$en" | cut -c1-3)
    f="$en"
    [ "$lang" = pt ] && f=$(ls docs/adr/pt-br/"$n"-*.md 2>/dev/null | head -n 1)
    [ -n "$f" ] || { echo "ADR $n has no copy in docs/adr/pt-br/" >&2; return 1; }
    status=$(sed -n 's/^\*\*Status:\*\* *\([a-z]*\).*/\1/p' "$en" | head -n 1)
    title=$(sed -n '1,3s/^# ADR [0-9]* · //p' "$f")
    echo "$n|$f|$status|$title"
  done
}

go_version() { sed -n 's/^go \([0-9]*\.[0-9]*\).*/\1/p' go.mod; }
toml_version() { sed -n "s/^$1 *= *\"\([0-9]*\.[0-9]*\).*/\1/p" app/batch/gradle/libs.versions.toml; }

sync_file() {
  local file="$1" lang="$2" tmp
  local phase_list adr_list modules
  phase_list=$(phases)
  adr_list=$(adrs "$lang")
  modules=$(ls -d infra/terraform/[0-9]*/ | wc -l | tr -d ' ')
  tmp=$(mktemp)
  PHASES="$phase_list" ADRS="$adr_list" awk \
    -v lang="$lang" -v go="$(go_version)" -v kotlin="$(toml_version kotlin)" \
    -v boot="$(toml_version spring-boot)" -v modules="$modules" '
    function phase_status(p) {
      if (total[p] == 0 || done[p] == 0) return "⬜"
      if (done[p] == total[p]) return lang == "pt" ? "✅ concluída" : "✅ done"
      return "🟡 " done[p] "/" total[p]
    }
    function badge(   i, open, c, next_phase, label) {
      for (i = 1; i <= np; i++) {
        if (done[order[i]] > 0 && done[order[i]] < total[order[i]]) { open = open (c++ ? "%2C%20" : "") order[i] }
        else if (done[order[i]] == 0 && next_phase == "") next_phase = order[i]
      }
      if (c) label = lang == "pt" ? (c > 1 ? "fases" : "fase") "%20" open "%20em%20andamento" \
                                  : (c > 1 ? "phases" : "phase") "%20" open "%20in%20progress"
      else if (next_phase != "") label = lang == "pt" ? "pr%C3%B3xima%3A%20fase%20" next_phase : "next%3A%20phase%20" next_phase
      else return lang == "pt" ? "conclu%C3%ADdo-22c55e" : "complete-22c55e"
      return label "-f59e0b"
    }
    # Replaces the text between a prefix and the first character of `stop` after it.
    function between(line, prefix, stop, value,   i, rest, j) {
      i = index(line, prefix); if (!i) return line
      rest = substr(line, i + length(prefix)); j = index(rest, stop); if (!j) return line
      return substr(line, 1, i + length(prefix) - 1) value substr(rest, j)
    }
    function mark(status) {
      if (status == "proposed")   return lang == "pt" ? " (proposto)" : " (proposed)"
      if (status == "superseded") return lang == "pt" ? " (substituído)" : " (superseded)"
      return ""
    }
    function add_missing_adrs(   i) {
      for (i = 1; i <= na; i++) if (!(num[i] in seen))
        print "| [" num[i] "](" path[num[i]] ") | " title[num[i]] mark(state[num[i]]) " |"
      in_adrs = 0
    }
    BEGIN {
      n = split(ENVIRON["PHASES"], l, "\n")
      for (i = 1; i <= n; i++) { split(l[i], f, " "); order[++np] = f[1]; done[f[1]] = f[2]; total[f[1]] = f[3] }
      n = split(ENVIRON["ADRS"], l, "\n")
      for (i = 1; i <= n; i++) { split(l[i], f, "|"); num[++na] = f[1]; path[f[1]] = f[2]; state[f[1]] = f[3]; title[f[1]] = f[4] }
    }
    /^!\[Status\]/       { $0 = between($0, "badge/status-", ")", badge()) }
    /^!\[Go\]/           { $0 = between($0, "badge/Go-", "-", go) }
    /^!\[Kotlin\]/       { $0 = between($0, "badge/Kotlin-", "-", kotlin) }
    /^!\[Spring Batch\]/ { $0 = between($0, "Boot%20", "-", boot) }
    /^!\[Terraform\]/    { $0 = between($0, "badge/Terraform-", "%20", modules) }
    /^\| \*\*[0-9]+ · /  {
      split($0, c, "|"); p = c[2]; sub(/^ \*\*/, "", p); sub(/ .*/, "", p)
      if (p in total) $0 = "|" c[2] "| " phase_status(p) " |" substr($0, length(c[2]) + length(c[3]) + 4)
    }
    /^\| \[[0-9][0-9][0-9]\]\(docs\/adr\// {
      id = substr($0, 4, 3); in_adrs = 1; seen[id] = 1
      if (!(id in state)) next                          # the ADR was removed
      sub(/ \((proposed|superseded|proposto|substituído)\) \|$/, " |")
      sub(/ \|$/, mark(state[id]) " |")
      $0 = between($0, "](", ")", path[id])
      print; next
    }
    in_adrs { add_missing_adrs() }
    { print }
    END { if (in_adrs) add_missing_adrs() }
  ' "$file" > "$tmp"
  if cmp -s "$tmp" "$file"; then rm "$tmp"; else cat "$tmp" > "$file"; rm "$tmp"; echo "updated $file"; fi
}

# The structure both languages must share: heading levels, table rows, code fences, images.
shape() {
  awk '
    /^```/ { print "fence"; code = !code; next }
    code   { next }
    /^#+ / { print $1 }
    /^\|/  { print "row" }
    /<img / { print "img" }' "$1"
}

check() {
  local status=0 f link
  for f in README.md README.pt-BR.md; do
    while IFS= read -r link; do
      [ -e "${link%%#*}" ] || { echo "$f: broken link: $link"; status=1; }
    done < <(grep -oE '(\]\(|src=")[^)"]+' "$f" | sed -E 's/^(\]\(|src=")//' | grep -vE '^(https?:|#|mailto:)' | sort -u)
  done
  if ! diff <(shape README.md) <(shape README.pt-BR.md) >/dev/null; then
    echo "README.md and README.pt-BR.md differ in structure (headings, tables, code blocks or images)"
    status=1
  fi
  [ $status -eq 0 ] && echo "readme: ok"
  return $status
}

case "${1:-}" in
  sync) sync_file README.md en; sync_file README.pt-BR.md pt ;;
  check) check ;;
  *) echo "usage: $0 sync | check" >&2; exit 2 ;;
esac
