# ADR 008 · Go at the edges, JVM for the batch engine

**Status:** accepted

## Context
The system has two kinds of work. The edge services (API, BFF, Integration and Projection) receive REST calls, stream progress over SSE and move messages between Kafka and MongoDB: small, stateless and I/O bound. The engine runs a contract's flow and processes payment return files of 1 to 2 GB in chunks, with restart after a crash: long, stateful and heavy on memory. ADR 004 already placed the first group in Go and the engine in Kotlin on the JVM, but never wrote down why, what it costs to have two languages, or which side resolves the catalogue's inheritance. ADR 002 originally left that to the engine, which would mean the same rule written in Go and in Kotlin.

## Decision
- **Go for the four edge services** (`app/api`, `app/bff`, `app/integration`, `app/projection`): small binaries, quick start, low memory and the standard library for HTTP, JSON and SSE.
- **Kotlin on the JVM (Java 25) with Spring Batch for the engine** (`app/batch`): chunked reads, partitioning, restart from the last committed chunk and a job repository come with the framework. The credit core is plain Kotlin with no Spring, in pure functions.
- **The inheritance rule lives only in Go, in the service that owns the catalogue (the API).** It resolves the **effective configuration** of every modality: the flow with its steps, the load, and the eligibility policy with its limits (ADR 007), each with the node it comes from.
- **The API serves the result as a versioned snapshot in Avro**, and the engine only consumes it. The engine never reads the catalogue events and never resolves inheritance. The snapshot **version** is the global position of the last catalogue event it includes (ADR 006). Catalogue writes are serialized, so one version always has one content. A snapshot is derived: the API can rebuild any version from the events.
- **The engine pins the snapshot version in `FlowStarted`**, together with the modality, the flow name and version, and the steps (ADR 002). A contract keeps the configuration it started with, whatever the catalogue becomes later.
- **How it travels:** the engine **fetches the snapshot over REST, by version**, and caches it; a version never changes, so the cache never goes stale. This stays the same after Kafka arrives. The API does not publish snapshots to Kafka: writing to Postgres and then to Kafka would be the dual write ADR 006 forbids.
- **Which version:** the one named in the message being processed (ADR 004), never "the latest I have". A file load keeps it as a job parameter, so a restart uses the same one (ADR 005).
- **When the version is not in the cache and the API is down, the engine waits and retries.** It never falls back to another version. Versions already cached keep working.
- **The Avro snapshot is a contract with its own version and compatibility rule.** Only compatible changes are allowed without a new schema version. The schema file lives in the repository, and a test checks compatibility until Schema Registry arrives in phase 6.
- The shared fixture `testdata/catalogue.json` stays. Go tests prove the inheritance against it, and the engine's tests can read its expected effective configuration as sample snapshot content.
- **One writer per aggregate stays.** The API writes the catalogue, the engine writes the contracts and the Projection writes MongoDB, each in its own language.

## Consequences
- Each part uses the tool that fits it: the engine gets restart and chunking without writing them, and the edges stay light.
- **The inheritance rule exists once.** There is no second implementation to keep in step, and the answer shown on the screens (the Projection, with the same Go code) and the answer used to process are the same.
- The result arrives ready for the batch, so a contract start is a lookup and not a walk up the hierarchy.
- Cost: **the snapshot is a versioned Avro contract** between Go and Kotlin that has to be designed, evolved and tested, and an incompatible change breaks the engine at run time unless the Schema Registry compatibility check catches it.
- Cost: the first contract of each new version waits for one REST call, and stops there if the API is down.
- Cost: ADR 002 said processing resolves inheritance from the Event Store. This ADR replaces that, and ADRs 002, 004 and 005 were changed to match. A catalogue change made after a message was accepted does not affect that message.
- Cost: two languages, two toolchains and two CI jobs, and the author has to be productive in both. The JVM engine also takes more memory and starts slower than a Go service (phase 5).

## Alternatives considered
- **The engine resolves inheritance itself, reading the catalogue from the Event Store (the original ADR 002):** the engine is independent of the API at run time and reads the source of truth. Rejected because the same rule would exist in Go and in Kotlin, and the shared fixture only protects the cases it contains.
- **The engine asks the API for the effective configuration at every contract start:** one rule, no snapshot. Rejected because it adds a synchronous call to every contract start. With a version to cache by, thousands of contracts share one call.
- **Push the snapshot through Kafka:** the engine would not depend on the API being up. Rejected because the API would write to two places (ADR 006), and a message could still arrive before the snapshot it needs.
- **Share the rule through generated code or WebAssembly:** a single implementation. Rejected as too much machinery for a rule of a few dozen lines, when a snapshot already gives one implementation.
- **Everything in Go:** one language and one copy of the rule. Rejected because chunking, partitioning and restart would have to be written and tested by hand, and those are the hardest parts of the batch.
- **Everything in Kotlin on the JVM:** one language and one copy of the rule. Rejected because the edge services would carry the JVM's memory and startup cost for little work, and the lab also exists to practise Go for this kind of service.
