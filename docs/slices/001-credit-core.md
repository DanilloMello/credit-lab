# Slice 001 · credit-core

**Status:** in progress

## Goal
The credit rules run as pure Kotlin functions with tests, before any database: Price and SAC schedules, late charges and delinquency buckets, versioned eligibility and a contract rebuilt as a fold of its events. `./gradlew test` in `app/batch` runs them in CI.

## Out of scope
- Partial payments, early payoff and renegotiation (a payment must match the amount due that day).
- Exponential pro rata and business-day calendars (linear pro rata, 30E/360 for the first period).
- Persistence, Kafka, Spring Batch: the core only returns events; phase 4 stores them.
- Reading `testdata/catalogue.json` from Kotlin (eligibility inheritance uses the same rule as ADR 002, tested with its own table).

## Context (5 items at most)
- `docs/backlog.md`, Phase 3: the six items.
- ADR 002: inheritance resolves to the nearest ancestor that defines a value.
- ADR 006: the Event Store is the source of truth; the state is derived from events.
- `app/batch/CLAUDE.md`: the core has no Spring, database or clock imports.
- `app/batch/core/build.gradle.kts`: the module that enforces it.

## Split
**Manual (Danillo):** package `com.danillomello.creditlab.domain` in `app/batch/core/src/`:
- `Money.kt`, `Rate.kt`: cents in `Long`, rates in `BigDecimal`, HALF_UP to the cent, 30E/360.
- `Schedule.kt`: Price and SAC, pro rata first period, last installment absorbs rounding.
- `Delinquency.kt`: late fee 2%, default interest 1% a month pro rata, buckets 1–30, 31–60, 61–90, 90+.
- `Eligibility.kt`: versioned policies, all rejection reasons, policy inherited through the hierarchy.
- `Contract.kt`: events, `evolve`/`replay`, `disburse`/`pay` returning `Outcome`.
- One test file per source file.

**Agent:**
- Gradle module `core` with no Spring dependency, wired into the `batch` build (so CI runs it).
- This slice, the README rows and the backlog ticks.
- Run `domain-reviewer` on the manual files and record the answers here.

## Done when
- [x] `app/batch/core` builds with no Spring on its classpath (a Spring import fails to compile)
- [ ] The core tests pass: Price 10,000 at 1% for 12 months is 888.49 with a last installment of 888.47; SAC 12,000 is 1,120.00 down to 1,010.00
- [ ] `scripts/check.sh all` passes
- [ ] `domain-reviewer` answers recorded below
- [x] README (EN and PT) updated

## Interview questions
Written by the `explain` skill at the end of the slice, answered by Danillo.

## Handoff
- The `core` module exists and is empty; the domain code is in the phase 3 guide, to be typed by hand.
- Local Java here is 21; the toolchain asks for 25, CI has it.
