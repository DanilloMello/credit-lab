# ADR 004 · API, Integration and contract processing

**Status:** accepted

## Context
We need to define who does what among the front end, the BFF, the API, the Integration service, Kafka and contract processing, and which formats travel at each point.

## Decision

**Components**
- **Front end (React):** the user picks contracts of the same flow, sets up the scenario (success or failure at each step) and starts the flow.
- **BFF (Go):** authentication, authorization and progress delivery over SSE. No business rules.
- **API (Go):** receives from the front end, over REST, the request that starts the contracts' flow, validates it and calls the Integration service **over REST**. Serves reads, registers the catalogue (ADR 003) and serves the effective configuration snapshot by version (ADR 008). It is the only writer of catalogue events.
- **Integration (Go):** the front door. Receives REST (including the API's call) and positional files (ADR 005), validates the format, **converts to Avro messages** and publishes to Kafka. Answers `202` to the API after publishing, without waiting for processing.
- **Spring Batch (Kotlin, on JVM 25):** the **flow engine**. Consumes the messages, fetches from the API the snapshot version each message names (ADR 008), decides eligibility (ADR 007), pins the contract's flow (ADR 002), runs the steps in order calling the simulated enablers and **writes the contract events** to the Event Store. It is the only writer of contract events. Publishes progress to a Redis Stream.
- **Projection (Go):** consumes the events and builds the read model in MongoDB. It is the only writer to MongoDB.

**Formats**
- Messages the Integration service publishes to Kafka: **Avro**, with Schema Registry. This is the contract between Go and Kotlin. Every message carries the **catalogue version** to process with: the Integration service asks the API for the latest one when it accepts the request or the file.
- Domain events: **JSON** with type and version inside the event.
- External inputs: REST and positional files. Webhooks come later.

**Output to the enablers (called by Spring Batch, per flow step)**
- Enablers stand for external systems: the channel is **REST or file**, both for `funding-request` and for `disbursement`.

**Source of truth**
- Everything that decides something in processing lives in the **Event Store** (PostgreSQL). MongoDB is derived, and Kafka is only transport. Kafka is never the origin of a fact.
- Real-time progress is ephemeral (Redis Stream → BFF → SSE) and never becomes a domain event.

## Consequences
- There is a single front door for everything that comes from outside, and the rest of the system only sees Avro messages.
- The Integration service needs an idempotency key (for example, the request id), because the API may retry the call if publishing to Kafka fails.
- Between the `202` and processing there is no contract event. In that window the dashboard shows "processing", from Redis.
- Schema Registry is one more component to run on kind.

## Alternatives considered
- **The API publishes straight to Kafka:** rejected, to keep the Integration service as the single front door and to simulate an external call.
- **Only the API writes events (including contract events):** rejected, because high-volume processing lives in Spring Batch.
- **Avro for every event:** rejected. In event sourcing the norm is to store events as JSON, which is readable and easy to debug.
- **Engine in Java:** possible, since the JVM and Spring Batch are the same. Kotlin was chosen to learn the language in this project, on the same base as another of the author's projects: Gradle with Kotlin DSL, versions pinned in `libs.versions.toml` and a Java 25 toolchain.
- **EventBridge and Step Functions instead of Kafka and Spring Batch:** left as a future experiment (backlog DT-18).

## See also
Event storage, concurrency control and publishing to Kafka (Outbox with Debezium) are in ADR 006.
