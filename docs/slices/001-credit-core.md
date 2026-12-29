# Slice 001 · credit-core

**Status:** in progress

## Goal
The credit rules run as pure Kotlin functions with tests, before any database: Price and SAC schedules, late charges and delinquency buckets, versioned eligibility and a contract rebuilt as a fold of its events. `./gradlew test` in `app/batch` runs them in CI.

## Out of scope
- Partial payments, early payoff and renegotiation (a payment must match the amount due that day).
- Exponential pro rata and business-day calendars (linear pro rata, 30E/360 for the first period).
- Persistence, Kafka, Spring Batch: the core only returns events; phase 4 stores them.
- Inheritance in Kotlin: the Go side resolves the catalogue and hands the batch the configuration already resolved, so the core receives the eligibility policy ready (ADR 008).

## Context (5 items at most)
- `docs/backlog.md`, Phase 3: the six items.
- ADR 007: eligibility is decided before the flow, on recorded facts; booking creates the schedule; servicing comes after.
- ADR 008: the API resolves inheritance and the engine receives the policy with its limits.
- ADR 006: the Event Store is the source of truth; the state is derived from events.
- `app/batch/CLAUDE.md`: the core has no Spring, database or clock imports.
- `app/batch/core/build.gradle.kts`: the module that enforces it.

## Split
**Manual (Danillo):** package `com.danillomello.creditlab.domain` in `app/batch/core/src/`:
- `Money.kt`, `Rate.kt`: cents in `Long`, rates in `BigDecimal`, HALF_UP to the cent, 30E/360.
- `Schedule.kt`: Price and SAC, pro rata first period, last installment absorbs rounding.
- `Delinquency.kt`: late fee 2%, default interest 1% a month pro rata, buckets 1–30, 31–60, 61–90, 90+.
- `Eligibility.kt`: versioned policies received already resolved, facts evaluated, all rejection reasons.
- `Contract.kt`: events, `evolve`/`replay`, `decide`/`book`/`pay` returning `Outcome`; approvals and rejections keep the facts.
- One test file per source file.

**Agent:**
- Gradle module `core` with no Spring dependency, wired into the `batch` build (so CI runs it).
- This slice, the README rows and the backlog ticks.
- Run `domain-reviewer` on the manual files and record the answers here.

## Done when
- [x] `app/batch/core` builds with no Spring on its classpath (a Spring import fails to compile)
- [x] The 33 core tests pass: Price 10,000 at 1% for 12 months is 888.49 with a last installment of 888.47; SAC 12,000 is 1,120.00 down to 1,010.00
- [ ] `scripts/check.sh all` passes
- [ ] `domain-reviewer` answers recorded below
- [x] README (EN and PT) updated

## Domain review (open)
Findings of `domain-reviewer`, still to be answered and fixed by hand. 1 and 2 were reproduced with a throwaway test.

1. `Schedule.kt`: Price, 10,000.00 at 1% for 360 months with a 46-day first period amortizes -49.93 in the first installment, so the balance rises to 10,049.93.
2. `Schedule.kt`: SAC, 6.30 for 420 months rounds the constant principal up, the balance goes negative (-2.08) and so does the last installment.
3. `Rate.kt`: does dividing the pro rata rate by 30 before multiplying by the amount break "rounds once"? (27,015.00, 1 day late.)
4. `Contract.kt`: `evolve` does not check that the event belongs to the same contract.
5. `Contract.kt`: where does the expected version of ADR 006 come from after `replay`? Decide before phase 4.
6. `Contract.kt`: which late policy applies to a contract already sold, and can an auditor tell it from `InstallmentPaid`?

## Interview questions
Written by the `explain` skill at the end of the slice, answered by Danillo.

## Handoff
- The domain code and its 33 tests are written (typed by hand by Danillo) and pass on Java 21 locally; CI runs them on Java 25.
- Next: answer the domain review above (1 and 2 are bugs), then the interview questions, and close the slice.
