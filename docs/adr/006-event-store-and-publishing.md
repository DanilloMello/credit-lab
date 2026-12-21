# ADR 006 · Event Store, concurrency and publishing to Kafka

**Status:** accepted (topic names are a proposal)

## Context
The Event Store is the source of truth (ADR 004). We need to define how events are stored, how two commands are kept from conflicting on the same aggregate and how events reach Kafka with no polling and no dual write.

## Decision

**Storage**
- One events table in **PostgreSQL**, with one stream per aggregate.
- Main columns: global position (sequence), `stream_id`, `version` (the event's number within the stream), `type`, event schema version, `data` (JSON), `metadata` (JSON) and occurrence time.
- Unique constraint on `(stream_id, version)`.
- The event body is **JSON** with type and version inside the event (ADR 004).

**Concurrency**
- **Optimistic, by expected version.** The writer states the version it read from the stream and tries to write the next one. If another command wrote first, the unique constraint fails and the command is rejected (or reread and retried, depending on the case).
- Commands that touch several streams (a fund born with program, product and modality) write all of them **in the same transaction**.
- **Catalogue writes are serialized.** Each catalogue transaction takes one Postgres advisory lock (`pg_advisory_xact_lock`) before it appends, and holds it until commit. Catalogue events then commit in position order. Contract writes do not take the lock.
- Each stream has a single logical writer: the API for the catalogue and Spring Batch for contracts (ADR 004).

**Publishing (Outbox with CDC)**
- The **events table itself is the outbox**: the event is written and becomes available in the Postgres transaction log, with no extra table and no dual write.
- **Debezium** (on Kafka Connect) reads the Postgres transaction log and publishes to Kafka, with no polling. Postgres runs with `wal_level=logical`.
- The Kafka message **key** is the `stream_id`, to keep each aggregate's events in order.
- Delivery is **at least once**, so consumers (the Projection, for example) are idempotent, using `stream_id` + `version`.
- Topics (proposal): one for catalogue events and one for contract events.

## Consequences
- Only what Postgres has committed is published.
- The catalogue version recorded in contract events (ADR 002) is the global position of the last event read. Positions in a sequence can commit out of order in general, but catalogue writes are serialized, so for the catalogue a position means **everything up to it**, and the same version always has the same content. This does not hold for contract events.
- Two more components to run on kind: Kafka Connect with Debezium, and Postgres with logical replication.
- Concurrency conflicts become an expected error, handled in the command.

## Alternatives considered
- **Polling the events table:** rejected, by explicit choice and because of unnecessary latency and load.
- **Separate outbox table:** rejected, because the events table already plays that role.
- **Publishing to Kafka straight from the application:** rejected, because it would skip the Event Store and create a dual write (ADR 004).
- **Pessimistic lock per stream:** rejected, because contention per stream is low and optimistic locking is the norm in event sourcing. The catalogue lock is a different thing: it orders commits across streams, which the expected version does not do, and the catalogue has few writes.

## To validate
Debezium running on kind, with Postgres in logical replication (backlog SP-03).
