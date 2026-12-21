# ADR 008 · Go at the edges, JVM for the batch engine

**Status:** proposed

## Context
The system has two kinds of work. The edge services (API, BFF, Integration and Projection) receive REST calls, stream progress over SSE and move messages between Kafka and MongoDB: small, stateless and I/O bound. The engine runs a contract's flow and processes payment return files of 1 to 2 GB in chunks, with restart after a crash: long, stateful and heavy on memory. ADR 004 already placed the first group in Go and the engine in Kotlin on the JVM, but never wrote down why, or what it costs to have two languages.

## Decision
- **Go for the four edge services** (`app/api`, `app/bff`, `app/integration`, `app/projection`): small binaries, quick start, low memory and the standard library for HTTP, JSON and SSE.
- **Kotlin on the JVM (Java 25) with Spring Batch for the engine** (`app/batch`): chunked reads, partitioning, restart from the last committed chunk and a job repository come with the framework. The credit core is plain Kotlin with no Spring, in pure functions.
- **The contract between the two is Avro with Schema Registry** (ADR 004). Neither side reads the other's code or database.
- **The inheritance rule exists in both languages.** The engine resolves the effective configuration when a contract's flow starts (ADR 002), and Go computes it for the read model that the screens display. Both are checked against the same expected results, in `testdata/catalogue.json`. A change to the rule is made in the two places in the same pull request.
- **One writer per aggregate stays.** The API writes the catalogue, the engine writes the contracts and the Projection writes MongoDB, each in its own language.

## Consequences
- Each part uses the tool that fits it: the engine gets restart and chunking without writing them, and the edges stay light.
- The shared fixture turns the duplicated rule into a test that fails when the two implementations disagree.
- Cost: two languages, two toolchains and two CI jobs, and the author has to be productive in both.
- Cost: the inheritance logic is written twice, and the fixture only protects the cases it contains.
- Cost: the Avro schema has to be generated and kept in sync for Go and for Kotlin, and an incompatible schema change breaks one side at run time unless the Schema Registry compatibility check catches it.
- Cost: the JVM engine takes more memory and starts slower than a Go service, so the container limits and JVM flags need care (phase 5).

## Alternatives considered
- **Everything in Go:** one language and one copy of the inheritance rule. Rejected because chunking, partitioning and restart would have to be written and tested by hand, and those are the hardest parts of the batch.
- **Everything in Kotlin on the JVM:** one language and one copy of the rule. Rejected because the edge services would carry the JVM's memory and startup cost for little work, and the lab also exists to practise Go for this kind of service.
- **Go edges, with the engine asking the API for the effective configuration:** removes the duplicated rule. Rejected because ADR 002 says processing reads the catalogue from the Event Store and resolves in memory, and a call to the API would add a runtime dependency to every contract start.
- **Share the rule through generated code or WebAssembly:** a single implementation. Rejected as too much machinery for a rule of a few dozen lines that a shared fixture can already police.
