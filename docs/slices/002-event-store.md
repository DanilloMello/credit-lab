# Slice 002 · event-store

**Status:** in progress

## Goal
A contract's events are written to Postgres and read back in order, and two writers can never both write the same version. `infra/scripts/up.sh` brings up Postgres on kind with the `events` table; `scripts/check.sh kt` proves append and read against a real Postgres.

## Out of scope
- Catalogue writes from the API, the advisory lock and the catalogue seed Job (next slice; same table, written from Go).
- Connecting the engine to Postgres on kind (the end-to-end slice): here the store only receives a `DataSource`. Spring Batch stays on H2.
- Debezium and Kafka (phase 6). `wal_level=logical` is set now, so the server needs no change then.
- Snapshots of long streams: a contract has tens of events.

## Context (5 items at most)
- ADR 006, "Storage" and "Concurrency": columns, unique `(stream_id, version)`, optimistic by expected version, one writer per stream.
- ADR 004: JSON body with type and version inside the event.
- `app/batch/core` `Contract.kt`: the `ContractEvent` types that become JSON.
- `infra/terraform/10-platform/main.tf` and `infra/scripts/up.sh`: where Postgres goes.
- `app/batch/build.gradle.kts` and `gradle/libs.versions.toml`: Postgres driver and Testcontainers.

## Split
**Manual (Danillo):** package `com.danillomello.creditlab.eventstore` in `app/batch/src/`:
- `PostgresEventStore.kt`: `append(streamId, expectedVersion, events)` and `read(streamId)`, in plain JDBC.
- `PostgresEventStoreTest.kt`: the cases below.

**Agent:**
- `db/migrations/V001__events.sql`: the `events` table, one set of migrations for both writers.
- Postgres in `10-platform`: StatefulSet with PVC, ConfigMap, Secret (generated, never committed), probes; migrations as a Job; `up.sh` waits for it.
- `EventStore.kt`: the types and the interface the manual code implements (`NewEvent`, `StoredEvent`, `AppendResult`).
- Test base class: Postgres in Testcontainers, with the same migration applied.
- `ContractEvent` to JSON and back, with one golden file per event type (needs the phase 3 core on `master`).
- README in both languages, backlog ticks.

## Suggested test cases (manual)
A new stream has version 0; its first event is version 1.

| # | Case | Expected | Why |
|---|---|---|---|
| 1 | Read an unknown stream | empty list | a new contract is not an error |
| 2 | Append 2 events with expected 0, read | versions 1 and 2, same order, same type, data and metadata | the fold depends on order |
| 3 | Append with expected 0, then 1 more with expected 1 | versions 1, 2 | normal path |
| 4 | Append with expected 1 when the stream is at 2 | `Conflict`, nothing written | somebody wrote first |
| 5 | Append with expected 5 when the stream is at 2 | `Conflict`, nothing written | the unique constraint does not catch this: version 6 is free, and the stream would get a gap |
| 6 | Append 2 events when the second one is invalid (body without `type`) | the database error surfaces, neither is written | a command is all or nothing, and only a version clash is a `Conflict` |
| 7 | Append to streams A and B, both with expected 0 | both accepted | versions are per stream |
| 8 | Two threads, same stream, same expected version, released together | one `Appended`, one `Conflict`, one event in the stream | the case the slice exists for |
| 9 | Append an empty list | `IllegalArgumentException` | a command with no events is a bug in the caller |

**Risks**
- After a unique violation Postgres aborts the transaction: roll back before using the connection again, and retry in a new transaction.
- Turn only the violation of `(stream_id, version)` into `Conflict` (SQLState `23505` plus the constraint name). Any other database error must surface.
- In case 8 the second insert waits for the first commit and fails only then. Reading the version first does not close that window; the constraint does.
- Order the read by `version`, not by `position` or time.

## Done when
- [x] The 9 cases above pass in `scripts/check.sh kt`
- [x] Every `ContractEvent` type survives JSON and back, and `replay` gives the same state
- [ ] After the full `infra/scripts/up.sh`, `\d events` on kind shows the table and the unique constraint, and the data survives deleting the pod
- [x] `scripts/check.sh all` passes
- [x] `domain-reviewer` and `code-reviewer` run
- [x] README (EN and PT) updated

## Interview questions
1. If the unique constraint already prevents duplicates, why check the version first?
2. Why is a conflict a return value and not an exception?
3. Why optimistic concurrency here, and not `SELECT ... FOR UPDATE`?
4. Why a JSON mapping by hand instead of serializing the data classes?

Open questions from `domain-reviewer`, for Danillo:
- Does the two-writer test fail on every run if the constraint is not handled? A deterministic version would hold the second writer between the version check and the first commit.
- `timestamptz` keeps microseconds and `Instant` nanoseconds: what comes back for `23:59:59.999999999`?
- `jsonb` does not keep the original text: does the store promise the same text or the same JSON?
- If `rollback()` also throws, which exception reaches the caller?

## Handoff
- Code done and merged. Open: run the full `infra/scripts/up.sh` on Danillo's machine and check `\d events` there.
- `scripts/check.sh kt` needs Docker running (Testcontainers).
- The Event Store lives in `app/batch/src`, not in `core`: `core` has no database dependency.
- Next slice: catalogue writes from the API, or connecting the engine to Postgres end to end.
