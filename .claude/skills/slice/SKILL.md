---
name: slice
description: Plans or runs a Credit Lab vertical slice from docs/slices/. Use when starting a work session, when asked for the "next slice", or when resuming a slice in progress.
---

# Vertical slice

A slice delivers one end-to-end behaviour, small enough for one session. The slice file is the only required context.

## No active slice: plan

1. `scripts/backlog.sh next` for the next items of the plan, and `scripts/slice.sh list` to see existing slices. Do not open finished slices.
2. `scripts/slice.sh new <short-name>` and fill in the new file:
   - Goal in 2 sentences at most, with an observable behaviour (an endpoint answers, a job writes events, the dashboard shows progress).
   - 5 context items at most: ADRs and files, with the part that matters. Find them with `grep -rn`, not by reading whole folders.
   - Split: whatever touches `.claude/manual-paths` is **Manual**; the rest is **Agent**.
   - Done criteria that a command can verify.
3. Show the draft to Danillo and stop. He approves or adjusts it before it runs.

## Active slice: run

1. Read the slice file and only its context items.
2. **Manual** part: write no code. Give, in text, the suggested test cases (input, expected output, why) and the risks. Stop and wait for Danillo if the agent part depends on it.
3. **Agent** part: implement in as few files as possible, one step per commit, in English.
4. Check with `scripts/check.sh` (or `kt`, `all`). Never paste the whole output; summarize the failure.
5. Update the README in both languages (`README.md`, `README.pt-BR.md`) if the slice changed what runs, how to run it, the roadmap status, the components or the ADR table.
6. Run the `code-reviewer` subagent with the diff (`git diff master...HEAD -- . ':!docs'`) and the slice path. If the slice had a manual part, also run `domain-reviewer` with the changed manual files. Fix what is yours; pass the rest to Danillo.
7. Run the `explain` skill on the agent part.
8. Update `Status` (`in progress`, `done`) and `Handoff` in the slice file.
9. Tick the items of `docs/backlog.md` the slice covered.
