# Backlog

The step-by-step plan for Credit Lab, one phase at a time. Tick items as they are done; the `backlog` skill shows the next item and keeps this file up to date.

**Tags:** `manual` = Danillo writes it by hand (tests first) · `agent` = Claude Code writes it, Danillo reviews and can explain it · `doc` = documentation · `adr` = decision record (English + `pt-br/`) · `post` = LinkedIn post (published in Portuguese; milestone posts also in English).

**Post focus:** building solutions for banking systems: why a design exists and which problem it solves, not language or tool details. The "Credit inside" series stopped after #1.

**Rule of thumb:** if an interviewer could ask you to explain it on a whiteboard, it is `manual`. Ideas parked for later are in [`backlog-futuro.md`](backlog-futuro.md).

---

## Phase 0 · Structure and hygiene

Goal: a clean, honest public repository before any post drives people to it.

- [x] `agent` Go services, Kotlin engine, Dockerfiles, kind, AWS Emulator, Terraform, `up.sh` / `down.sh`
- [x] `agent` Agent harness: `CLAUDE.md`, hooks, skills, reviewers, slices
- [x] `agent` Minimal CI (`go test`, `gradle test`)
- [x] `doc` README in English and Portuguese; ADRs 001–006 in both languages
- [x] `agent` Untrack the kubeconfig (`infra/terraform/00-cluster/event-arch-config`) and `app/batch/target/`
- [x] `agent` Move host ports to 18080+ with a configurable offset (Windows reserves 8080), and make `up.sh` say when Docker is not responding
- [x] `manual` Recreate the kind cluster so the old key is worthless (`down.sh` then `up.sh`)
- [x] `agent` Add secret scanning (gitleaks) to CI
- [x] `agent` Rename what still says event-arch: `go.mod` module path, Kotlin package `eventarch`, kind cluster, image and bucket names
- [x] `manual` Set the GitHub repo description (still "Projeto Catálogo: Event Sourcing"; agent access cannot change repo settings)
- [x] `manual` Update the Credit Lab entry in the CV to what exists today ("in progress: …")
- [x] `post` Credit inside #1: a contract's lifecycle, from eligibility to settlement (drafted; can go out now, no repo link)
- [x] `post` Building a credit engine in public, and what I write by hand vs with an agent (drafted; after the hygiene items)

## Phase 1 · Documentation

- [x] `doc` Test catalogue with 30 nodes, simulated enablers, future backlog
- [x] `adr` ADRs 001 to 006

## Phase 2 · Domain map and catalogue

Goal: the project speaks the language of credit, and catalogue inheritance passes the 30-node test catalogue.

- [x] `adr` ADR 007 · Credit domain map: `request` → funding request; `pay` → disbursement; `recover` → booking; servicing comes after the flow; eligibility as a versioned policy registered as data
- [x] `adr` ADR 008 · Go at the edges, JVM for the batch engine: the trade-off and its cost (two languages, versioned Avro snapshot of the effective configuration)
- [x] `agent` Rename the catalogue package to English identifiers (`Fund`, `Program`, `ErrInvalidCode`…) and fix the typos in the error messages
- [x] `manual` Catalogue inheritance in Go: nodes, levels, flows and effective configuration, table-driven tests
- [x] `agent` Export the 30-node expected results as a JSON fixture shared by Go and Kotlin tests (`testdata/catalogue.json`)
- [x] `manual` Make the Go tests read the fixture and pass for all 30 nodes
- [x] `agent` Step names of ADR 007 in `testdata/catalogue.json` and in `TestNewFlowVersionAffectsNobody` (`"request"` → `"funding-request"`), in the same commit
- [x] `post` Go at the edges, JVM in the batch: why two languages (ADR 008)
- [ ] `post` Why a catalogue with inheritance: a new banking product with no new code (ADR 002, with the existing animation)

## Phase 3 · Credit core (Kotlin, no infrastructure)

Goal: the credit rules exist as pure functions with tests, before any database.

- [x] `agent` Create the `domain` module/package in `app/batch` with no Spring dependency, and wire it into CI
- [x] `manual` Money type and rounding rules (no floating point)
- [x] `manual` Repayment schedule: Price (annuity) and SAC (constant amortization), pro rata interest
- [x] `manual` Installment payment: balance evolution, late fee and default interest, delinquency buckets (1–30, 31–60, 61–90, 90+)
- [x] `manual` Versioned eligibility policy, received with its limits already resolved by the API, evaluated on recorded facts, with every rejection reason
- [x] `manual` Contract state as a fold of events; sealed classes for results
- [ ] `agent` Run `domain-reviewer` on the module and record the answers in the slice
- [ ] `post` SAC vs Price as pure functions: the same loan, two repayment schedules
- [ ] `post` Why functional programming for credit rules: same input, same result, easy to test and to audit

## Phase 4 · Event Store and first vertical slice

Goal: a contract goes from API to engine to Event Store end to end. The project becomes a showcase here.

- [x] `agent` Postgres on kind: StatefulSet with PVC, ConfigMap and Secret, probes, migrations as a Job
- [x] `agent` Events table and migrations (ADR 006)
- [ ] `manual` Append with expected version (optimistic concurrency) and stream read
- [ ] `manual` Eligibility policy as the third inheritable setting in the Go catalogue: policy library, `SetPolicy`, `Effective.Policy` (ADR 007)
- [ ] `agent` Policies in the test catalogue and in `testdata/catalogue.json`
- [ ] `agent` Catalogue commands in the API, serialized by an advisory lock (ADR 006), and the seed from the test catalogue
- [ ] `agent` Effective configuration snapshot served by version: Avro schema with a compatibility test, engine client with cache (ADR 008)
- [ ] `agent` Applicant data and credit terms in the load layouts (ADR 007)
- [ ] `agent` API → engine over REST for this phase (short ADR: Kafka comes in phase 6)
- [ ] `agent` Engine decides eligibility, requests funding, disburses and books the contract, writing the events
- [ ] `manual` Concurrency scenario: two writers on the same contract, the loser rereads and retries
- [ ] `agent` k6 load test that counts version conflicts and proves no double effect
- [ ] `doc` README: phase status, how to run the slice
- [ ] `post` Why Event Sourcing in a banking system: the history of a contract is the data
- [ ] `post` Milestone: the first end-to-end slice — "a contract's state is the sum of its events" (PT + EN)
- [ ] `post` Two processes, the same installment, at the same time: optimistic concurrency in practice

## Phase 5 · Batch load, quarantine and live dashboard

Goal: a 1–2 GB payment return file is processed in chunks, bad lines are quarantined, and progress shows live over SSE.

- [ ] `agent` Return file generator (CNAB-like layout, 1–2 GB, configurable share of invalid lines)
- [ ] `agent` Spring Batch job: read from the bucket in chunks, partitioned, restartable
- [ ] `manual` Line validation rules and the quarantine decision (reason per line)
- [ ] `manual` Payment posting: settle paid installments, mark overdue ones (idempotent by contract + installment)
- [ ] `agent` Quarantine store, report for the sender and reprocessing after correction
- [ ] `agent` Progress: engine → Redis Stream → BFF → SSE (`Last-Event-ID`, heartbeat)
- [ ] `agent` Single-page dashboard served by the BFF (rows read/written/quarantined, rows per second, latest events)
- [ ] `agent` K8s: JVM within the container limit, graceful shutdown
- [ ] `manual` Kill the engine pod mid-load and measure the resume (time, rows reprocessed)
- [ ] `doc` Record the numbers: rows per second, memory, resume time
- [ ] `agent` Live system view, simulated: the component map animates one contract flow, with the timeline, the stored events and a text for each step (after the items above; draft in the project files, `live-view/index.html`)
- [ ] `adr` Live view progress: every component on the path publishes to the Redis Stream with the same request id (ADR 004 has only the engine publishing)
- [ ] `agent` Live system view on real events: Redis Stream → BFF → SSE replaces the simulation (the Kafka, Debezium and Projection hops join in phase 6)
- [ ] `post` Milestone with video: 2 GB of payment returns, live progress over SSE, real numbers (PT + EN)
- [ ] `post` 2 million lines, 10 thousand invalid: quarantine instead of rejecting the file
- [ ] `post` I killed the process halfway: how the batch resumes without processing a payment twice

## Phase 6 · Publishing and reading (CDC)

Goal: events reach Kafka with no dual write, and the read model follows.

- [ ] `agent` Postgres with `wal_level=logical`, Debezium on Kafka Connect, Strimzi through Helm (spike SP-03)
- [ ] `agent` Schema Registry and Avro between Integration and engine (spike SP-04)
- [ ] `agent` Replace the phase 4 REST call with messages
- [ ] `manual` Idempotent consumer rule in the Projection (`stream_id` + `version`)
- [ ] `agent` Projection → MongoDB read model
- [ ] `post` Outbox via CDC: publishing events with no dual write and no polling

## Phase 7 · Policy replay (champion/challenger)

Goal: change the eligibility policy and see its effect on past contracts, with no side effects.

- [ ] `manual` Replay: read events, apply eligibility v2 with pure functions, compare with v1
- [ ] `agent` Comparison report and dashboard table (who enters, who leaves, by reason)
- [ ] `post` Milestone: I changed the policy and reprocessed the past (PT + EN)
- [ ] `post` Series wrap-up: what Event Sourcing gave credit auditing (PT + EN)

## Phase 8 · Observability

- [ ] `agent` Batch metrics and one trace from file to event
- [ ] `doc` Final README pass and the CV entry rewritten with real results

---

## Later

Kept out of the main path on purpose: IOF and CET, bureau score and credit limit, micro-frontends, RAG, EKS, the Step Functions version, Gateway API, NetworkPolicy, HPA. Details and triggers in [`backlog-futuro.md`](backlog-futuro.md).
