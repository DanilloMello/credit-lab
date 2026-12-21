---
name: backlog
description: Shows where Credit Lab stands and what to do next from docs/backlog.md, ticks items off and adds new ones. Use when Danillo asks "what's next", "where are we", to mark something done, or when a slice finishes.
---

# Backlog

`docs/backlog.md` is the plan: one section per phase, one checkbox per task, each tagged `manual`, `agent`, `doc`, `adr` or `post`.

## Where are we / what's next

1. Run `scripts/backlog.sh status` and `scripts/backlog.sh next`. Do not read the whole file.
2. Answer in Portuguese, in a few lines: the current phase, the next items, and who does each one (`manual` is Danillo's; `agent` is yours).
3. If the next item is `agent` work, offer to turn it into a slice (`slice` skill). If it is `manual`, offer suggested test cases in text.
4. If a `post` is due (the phase's code items above it are done), say so and offer to draft it, following the content rules: a credit topic, a decision of his, evidence (number, video, code), the repo link only in the first comment.

## Tick or add items

- Tick an item only when it is really done: code merged, ADR in both languages, post published (Danillo says so).
- When a slice finishes, tick the items it covered in the same PR.
- New work goes under its phase with a tag. Work that does not belong to the current plan goes to `docs/backlog-futuro.md`, not here.
- After ticking, run `scripts/readme.sh sync`: it updates the roadmap status in both READMEs.
