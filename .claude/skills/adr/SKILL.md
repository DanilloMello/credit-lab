---
name: adr
description: Drafts a new ADR in English and Portuguese in the project's format. Use when an architecture decision changes or when something would break an existing ADR.
---

# ADR

1. Next number: `ls docs/adr | grep -E '^[0-9]' | tail -n 1`.
2. Write the English file `docs/adr/NNN-short-title.md` with exactly these sections:

```markdown
# ADR NNN · Title

**Status:** proposed

## Context
The problem in 2 to 4 sentences, and what forces the decision.

## Decision
- Short bullets, key terms in bold.

## Consequences
- What gets easier and what gets more expensive. Always name a cost.

## Alternatives considered
- **Alternative:** why it was rejected.
```

3. Write the Portuguese copy at `docs/adr/pt-br/NNN-short-title.md` (same number, Portuguese title), with the sections `Contexto`, `Decisão`, `Consequências`, `Alternativas consideradas` and `**Status:** proposto`.
4. The decision is Danillo's. Draft the alternatives with honest pros and cons and leave the status as proposed.
5. If it replaces an older ADR, add to the old one (both languages): `**Status:** superseded by ADR NNN`.
6. Run `scripts/readme.sh sync` to add the row to the ADR table in both READMEs, then fix any README prose the decision makes false.
