# Credit Lab

A credit contract servicing engine, built as a lab: Event Sourcing, high-volume batch processing and auditability.
Go for the edge services (`app/api`, `app/bff`, `app/integration`, `app/projection`), Kotlin with Spring Batch for the engine (`app/batch`), local infra in `infra/` (kind, Terraform, AWS Emulator). One `go.mod`, at the root.

## Language

- **Everything in the repository is in English:** code, identifiers, comments, tests, commit messages, PRs, slices and docs.
- **ADRs are bilingual.** English is canonical in `docs/adr/`; the Portuguese copy lives in `docs/adr/pt-br/` with the same number. Change both in the same commit.
- **README is bilingual.** `README.md` (English) and `README.pt-BR.md` (Portuguese) stay in sync.
- Talk to Danillo in Portuguese in the conversation.
- Domain vocabulary: fund, program, product, modality (the catalogue levels), contract, installment, flow, step, enabler, eligibility, funding request, disbursement, servicing, delinquency, payoff. Events are past tense in English (`FlowStarted`, `InstallmentPaid`).

## How we work

- **The plan is `docs/backlog.md`**, one section per phase. `scripts/backlog.sh next` shows what comes next; the `backlog` skill ticks items off.
- **One vertical slice per session.** The active slice is a file in `docs/slices/`. Read it first: it states the goal, what is manual and what is yours, and when it is done. No slice yet: use the `slice` skill to draft one.
- **Lean context.** Read only what the slice lists. Do not read ADRs, docs or whole modules "to understand"; `grep` and open excerpts. Never read `docs/fase-0.md`, `docs/arquitetura.html`, `docs/assets/`, build output, `.terraform/` or kubeconfig files.
- **Check with the script, not ad hoc commands.** `scripts/check.sh` (Go), `scripts/check.sh kt` (Kotlin), `scripts/check.sh all`. It prints failures only.
- **Manual paths.** The paths in `.claude/manual-paths` are written by hand by Danillo. There you only read and suggest in text (test cases, names, risks). A hook blocks writes.
- **Every PR updates the README** (both languages) when it changes what runs, how to run it, the roadmap status, the components or the ADR table. A PR that changes none of these says so in its description.
  - Do not edit the roadmap status, the ADR table or the version badges by hand: run `scripts/readme.sh sync`. The `readme` workflow runs it again after every merge to `master`.
  - The prose is yours to keep true: the "What runs today" note, "Where the project stands", the component table, the flows and the diagrams. When an ADR changes who does what, `grep` the README for the old rule in both languages.
  - `scripts/readme.sh check` must pass (CI runs it on every PR).
- **End of session:** update `Status` and `Handoff` in the slice file, in a few lines, so the next session starts with no history.

## Code rules

- ADRs in `docs/adr/` are law. If something asks you to break one, stop and propose a new ADR (`adr` skill).
- Go: standard library first, table-driven tests, errors wrapped with `%w`, no web framework.
- Kotlin: credit core without Spring, pure functions, `val`, data and sealed classes; side effects at the edges.
- One writer per aggregate: the API writes the catalogue, the engine writes contracts, the Projection writes MongoDB.
- The Event Store (Postgres) is the source of truth. Kafka is transport; MongoDB and Redis are derived.

## Commits

Small, one slice step per commit, imperative English (`add return file reader`). Agent commits carry the `Co-Authored-By` trailer.

## Review

At the end of a slice, run one reviewer in a separate context, passing only the diff and the slice path:
- `code-reviewer` for what you wrote;
- `domain-reviewer` for what changed in manual paths.
Use no other subagents.
