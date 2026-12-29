# Slice 002 · event-store

**Status:** draft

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
- `db/migrations/V1__events.sql`: the `events` table, one set of migrations for both writers.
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
| 6 | Append 3 events when only the second one collides | `Conflict`, none of the 3 written | a command is all or nothing |
| 7 | Append to streams A and B, both with expected 0 | both accepted | versions are per stream |
| 8 | Two threads, same stream, same expected version, released together | one `Appended`, one `Conflict`, one event in the stream | the case the slice exists for |
| 9 | Append an empty list | your decision: reject it or do nothing | say which, and test it |

**Risks**
- After a unique violation Postgres aborts the transaction: roll back before using the connection again, and retry in a new transaction.
- Turn only the violation of `(stream_id, version)` into `Conflict` (SQLState `23505` plus the constraint name). Any other database error must surface.
- In case 8 the second insert waits for the first commit and fails only then. Reading the version first does not close that window; the constraint does.
- Order the read by `version`, not by `position` or time.

## Done when
- [ ] The 9 cases above pass in `scripts/check.sh kt`
- [ ] Every `ContractEvent` type survives JSON and back, and `replay` gives the same state
- [ ] After `infra/scripts/up.sh`, `\d events` on kind shows the table and the unique constraint, and the data survives deleting the pod
- [ ] `scripts/check.sh all` passes
- [ ] `domain-reviewer` and `code-reviewer` run
- [ ] README (EN and PT) updated

## Interview questions
Written by the `explain` skill at the end of the slice, answered by Danillo.

## Handoff
- Draft waiting for Danillo's approval; nothing implemented.
- From this slice on, `scripts/check.sh kt` needs Docker running (Testcontainers).
- When approved, add the two manual files to `.claude/manual-paths`.
