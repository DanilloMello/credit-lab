<div align="center">

# Credit Lab

**A credit contract engine built as a lab:** Event Sourcing, high-volume batch, CQRS, Outbox via CDC and processing flows that change through configuration, with no new code.

**English** · [Português](README.pt-BR.md)

![Status](https://img.shields.io/badge/status-phases%202%2C%203%2C%204%20in%20progress-f59e0b)
![Go](https://img.shields.io/badge/Go-1.27-00ADD8?logo=go&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white)
![Spring Batch](https://img.shields.io/badge/Spring%20Batch-Boot%204.2-6DB33F?logo=spring&logoColor=white)
![Kubernetes](https://img.shields.io/badge/Kubernetes-kind-326CE5?logo=kubernetes&logoColor=white)
![Terraform](https://img.shields.io/badge/Terraform-4%20modules-844FBA?logo=terraform&logoColor=white)
![AWS](https://img.shields.io/badge/AWS%20Emulator-S3%20%2B%20SQS-FF9900?logo=amazonwebservices&logoColor=white)

</div>

---

## Contents

- [What it is](#what-it-is)
- [What it sets out to prove](#what-it-sets-out-to-prove)
- [The architecture in motion](#the-architecture-in-motion)
- [Components](#components)
- [The three flows](#the-three-flows)
- [The domain](#the-domain)
- [Where the project stands](#where-the-project-stands)
- [How to run](#how-to-run)
- [Roadmap](#roadmap)
- [Architecture evolution (backlog)](#architecture-evolution-backlog)
- [Recorded decisions (ADRs)](#recorded-decisions-adrs)
- [Repository layout](#repository-layout)
- [How the project is run](#how-the-project-is-run)

---

## What it is

Credit Lab is a **credit contract servicing engine** built for study and as a portfolio piece. The data is made up, but the design has the problems that show up in real credit and batch processing systems:

- A **catalogue tree** (fund → program → product → modality) where each branch can have **different processing**: more steps, fewer steps, integrations of its own.
- **Credit rules** as pure functions: Price and SAC schedules, late fee and default interest, delinquency buckets and a versioned eligibility policy.
- **Contracts** that arrive through **file loads** into a bucket, in volume, and go through a flow of steps that call external systems.
- A screen that follows everything **in real time**.

The external systems (the *enablers*) are **simulated**: they wait a while and answer success or failure according to a code (`return_code`) the user picks. That makes it possible to set up any scenario, failures included, and watch how the architecture behaves.

> **What runs today:** the local infrastructure, the services answering health checks, the catalogue inheritance as tested Go code, and the credit rules as tested Kotlin code. The engine does not call those rules yet, Postgres runs in the cluster with the events table but no running service writes to it yet, and Kafka, Debezium, MongoDB and Redis are not in the cluster yet. This README describes the target design; [Where the project stands](#where-the-project-stands) says what exists.

---

## What it sets out to prove

The project exists to test these hypotheses with running code. Each one has a decision recorded in an ADR and a point in the roadmap where it gets validated.

| Hypothesis | How the project puts it to the test |
|---|---|
| **The Event Store can be the single source of truth** | Everything that decides something is read from PostgreSQL. MongoDB is derived, and Kafka is only transport. |
| **Events can be published with no dual write and no polling** | The events table itself is the outbox; Debezium reads the transaction log (CDC) and publishes to Kafka. |
| **A new flow needs no new code** | Flows are versioned data, inherited through the hierarchy. A branch changes its processing with registration alone. |
| **A contract never switches flow halfway** | The API resolves the flow, and the engine pins it in the `FlowStarted` event with the version of the configuration snapshot used. |
| **Large files do not go through the broker** | *Claim check*: only the link travels through Kafka; Spring Batch reads the file from the bucket in chunks. |
| **At-least-once delivery is safe** | Idempotent consumers (`stream_id` + `version`; `bucket` + `key` + `etag` for loads). |
| **Go and Kotlin talk through an explicit contract** | Avro messages with Schema Registry between the Integration service (Go) and the engine (Kotlin). |
| **The infrastructure comes up from scratch with one command** | Local Kubernetes (kind), AWS Emulator and modular Terraform, orchestrated by `up.sh`. |

---

## The architecture in motion

The animation walks through the three main flows. Each colour is a zone of responsibility, and a pulse on a component means it just received something.

<p align="center">
  <img src="docs/assets/arquitetura-fluxos.svg" alt="Animation of the three architecture flows: catalogue registration, starting a contract's flow and file load" width="100%">
</p>

> The interactive version, with pause, step by step and speed, is in [`docs/arquitetura.html`](docs/arquitetura.html) (Portuguese). Download it and open it in a browser.

---

## Components

| Zone | Component | Technology | Role |
|---|---|---|---|
| Entry | **Front end** | Single page served by the BFF | Sets up the scenario (success or failure per step), starts the flow and follows the dashboard. |
| Entry | **BFF** | Go | Authentication, authorization and real-time progress over SSE. No business rules. |
| Write | **API** | Go | Receives REST, validates and calls the Integration service. Registers the catalogue: it is the **only** writer of catalogue events. Resolves inheritance and serves the **effective configuration snapshot**, in Avro, by version. |
| Write | **Event Store** | PostgreSQL | Source of truth. One stream per aggregate, optimistic concurrency by version, events in JSON. |
| Integration | **Integration** | Go | The front door: receives REST and positional files, validates and publishes **Avro** to Kafka, naming the catalogue version to process with. Answers `202`. |
| Integration | **Bucket + queue** | S3 + SQS (AWS Emulator) | The file lands in the bucket and S3 notifies through a queue, with a DLQ after 3 attempts. |
| Messaging | **Kafka + Schema Registry** | Kafka, Avro | Transport. Never the origin of a fact. |
| Messaging | **Debezium** | Kafka Connect, CDC | Reads the Postgres transaction log and publishes the events, keyed by `stream_id`. |
| Processing | **Spring Batch** | Kotlin, Spring Boot 4, JVM 25 | The **flow engine**: fetches the snapshot version the message names, decides eligibility, pins the flow, calls the enablers and writes the contract events. It never resolves inheritance. |
| Processing | **Enablers** | simulated (REST and file) | The external systems. They answer according to the step's position in `return_code`. |
| Read | **Projection** | Go | Consumes the events and builds the read model, including each node's effective configuration. |
| Read | **MongoDB** | MongoDB | Read model for the screens. Shows, never decides. |
| Real time | **Redis Stream** | Redis | Ephemeral progress up to the dashboard. Never becomes a domain event. |

**One writer per aggregate:** the API writes the catalogue, Spring Batch writes contracts and the Projection writes MongoDB. Nobody writes what belongs to someone else.

---

## The three flows

<details open>
<summary><b>1 · Register in the catalogue</b>: a fund is born with a program, product and modality in one transaction</summary>

```mermaid
sequenceDiagram
    autonumber
    actor U as User / seed
    participant API as API (Go)
    participant ES as Event Store (Postgres)
    participant DBZ as Debezium
    participant K as Kafka
    participant P as Projection (Go)
    participant M as MongoDB
    U->>API: RegisterFund (with flow, load and eligibility policy)
    API->>API: validates minimal birth, codes, and that flow and policy exist
    API->>ES: FundRegistered, ProgramRegistered,<br/>ProductRegistered, ModalityRegistered (1 transaction)
    ES-->>DBZ: transaction log (WAL)
    DBZ->>K: catalogue events (key = stream_id)
    K->>P: consumes
    P->>M: effective configuration of each node, with the origin of each value
```
</details>

<details>
<summary><b>2 · Start a contract's flow</b>: the user sets up the scenario and follows it in real time</summary>

```mermaid
sequenceDiagram
    autonumber
    actor F as Front end
    participant B as BFF
    participant API as API
    participant I as Integration
    participant K as Kafka
    participant SB as Spring Batch
    participant E as Enabler
    participant ES as Event Store
    participant R as Redis Stream
    F->>B: start flow (contracts + return_code)
    B->>API: REST (authenticated)
    API->>I: REST
    I->>API: latest catalogue version?
    I->>K: Avro message (with the catalogue version)
    I-->>API: 202 Accepted
    K->>SB: consumes
    SB->>API: snapshot of that version (cached)
    SB->>ES: ContractApproved (or ContractRejected, and it stops here)
    SB->>ES: FlowStarted (flow pinned from the snapshot)
    loop each step of the flow
        SB->>E: calls the step's enabler
        E-->>SB: success or failure (return_code position)
        SB->>ES: StepCompleted / StepFailed
        SB->>R: progress
        R-->>B: reads the stream
        B-->>F: SSE
    end
    Note over SB,ES: booking creates the installments (ContractBooked) and the contract is active.<br/>ContractSettled comes when the last installment is paid
    Note over ES,F: Debezium → Kafka → Projection → MongoDB updates the dashboard
```
</details>

<details>
<summary><b>3 · File load</b>: the content never travels through Kafka</summary>

```mermaid
sequenceDiagram
    autonumber
    participant S3 as S3 bucket
    participant Q as SQS queue
    participant I as Integration
    participant K as Kafka
    participant SB as Spring Batch
    participant ES as Event Store
    S3->>Q: ObjectCreated (F1/P1/... + layout mask)
    Q->>I: notification (at least once)
    I->>I: node by prefix, layout by mask, validates structure
    I->>K: FileReceived (only bucket, key, size, etag and catalogue version)
    K->>SB: consumes
    SB->>S3: reads the file in chunks
    SB->>ES: ContractLoaded per line (duplicates ignored)
    Note over I,SB: idempotency by bucket + key + etag
```
</details>

---

## The domain

### Hierarchy and identity

The catalogue is a tree with **four fixed levels**. A contract is identified by its **full path plus the number** that comes in the file line, for example `F1-P1-PR1-M1 #42`. Codes are unique only among siblings, so `F1-P1` and `F2-P1` are different nodes.

### Dynamic flows and inheritance

This is the heart of the project.

- The engine knows a **step registry** in code: `funding-request`, `disbursement`, `booking`, `antifraud` and `notify`, each with its implementations (`rest`, `file`, `installments/v1`...).
- A **flow** is an **ordered, versioned and immutable** list of those steps. Changing a flow means registering a new version.
- Each node **points to a flow** or **inherits** its parent's. The fund always defines one, and it is the default for everything below it.
- **The inheritance rule exists once, in Go.** The API resolves the effective configuration of every modality and serves it as a versioned snapshot; the Kotlin engine fetches it over REST, by version, and caches it ([ADR 008](docs/adr/008-go-at-the-edges-jvm-for-the-engine.md)).
- The flow is **pinned when** the contract's flow starts. If the node changes later, contracts already started do not.
- **Eligibility** is decided before the flow starts, by a versioned policy registered as data and inherited like the flow. Approvals and rejections are both recorded, with the facts evaluated ([ADR 007](docs/adr/007-credit-domain-map.md)).
- The animations still show the earlier step names (`request`, `pay`, `recover`).

<p align="center">
  <img src="docs/assets/heranca-e-execucao.svg" alt="Animation: modality M1 inherits antifraude/v1 from its product and fails at antifraud with return code 01000; M2 defines padrao/v1 and settles with 000" width="100%">
</p>

| Flow | Steps |
|---|---|
| `default/v1` | funding-request(rest) → disbursement(rest) → booking(installments/v1) |
| `default/v2` | funding-request(rest) → disbursement(rest) → booking(installments/v2) |
| `file/v1` | funding-request(file) → disbursement(file) → booking(single-installment) |
| `antifraud/v1` | funding-request(rest) → antifraud → disbursement(file) → notify(rest) → booking(single-installment) |
| `direct-payment/v1` | funding-request(file) → disbursement(rest) |

The test catalogue has **30 nodes** (2 funds, 4 programs, 8 products and 16 modalities) designed to exercise every inheritance case: pure inheritance, override at each level, going back to the grandparent's value, defining the same value as the parent, different versions of the same flow. The expected effective configuration of each modality is tabulated, and the Go tests check all 30 nodes against it. See [`docs/catalogo-de-teste.md`](docs/catalogo-de-teste.md) (Portuguese). The same expectations are exported to [`testdata/catalogue.json`](testdata/catalogue.json), the fixture the Go tests read and the engine's tests can reuse as sample snapshot content.

### Contract lifecycle and `return_code`

```mermaid
stateDiagram-v2
    direction LR
    state "In progress (step X)" as InProgress
    state "Failed at step X" as Failed
    [*] --> Loaded: file load
    Loaded --> Rejected: ContractRejected
    Loaded --> InProgress: ContractApproved, FlowStarted
    InProgress --> InProgress: StepCompleted (next step)
    InProgress --> Failed: StepFailed
    InProgress --> Active: every step succeeded
    InProgress --> Settled: every step succeeded, flow with no booking
    Active --> Settled: last installment paid
    Rejected --> [*]
    Failed --> [*]
    Settled --> [*]
```

`return_code` has **one position per step** of the flow: `0` is success and `1` is failure. The first failure stops the flow. In `antifraud/v1`, `01000` fails at antifraud; in `default/v1`, `000` leaves the contract active, with its installments to pay. The simulated texts and timings of each enabler are in [`docs/enablers-simulados.md`](docs/enablers-simulados.md) (Portuguese).

---

## Where the project stands

The **structure and the local infrastructure** are done and come up with one command. The **catalogue inheritance** is written and tested in Go, not yet exposed by the API. The **credit core** is written and tested in Kotlin; nothing calls it yet. The **Event Store** has its database and its events table; the engine can append and read contract events with optimistic concurrency, but no job calls it yet, so no event is stored in the cluster. Status per phase is in the [roadmap](#roadmap).

### What exists

- **4 Go services** (`api`, `bff`, `integration`, `projection`) in a single Go module (`go.mod` at the root), with `GET /health` on `net/http`, table-driven tests and *distroless* images.
- **Catalogue domain in Go** (`app/internal/catalogue`): the four levels, versioned and immutable flows, and the effective configuration of each node with the origin of each value, tested against the 30-node fixture.
- **Kotlin engine** (`batch`): Spring Batch on Spring Boot 4.2, Gradle Kotlin DSL, versions in `libs.versions.toml` and a Java 25 toolchain, answering `/actuator/health`. The credit core is a separate Gradle module, `core`, with no Spring on its classpath. It holds money and rates, Price and SAC schedules, late charges and delinquency buckets, versioned eligibility and the contract as a fold of its events, with 33 tests.
- **Local Kubernetes with kind**, with the services exposed through NodePorts mapped to host ports 18080 to 18084.
- **Postgres 18** inside the cluster (StatefulSet with its own volume, logical replication on), with the `events` table created by a Flyway Job from `db/migrations`. The engine's tests run against a real Postgres with the same migrations, through Testcontainers.
- **AWS Emulator** (AWS's official emulator) inside the cluster, with an **S3 bucket, SQS queue, DLQ and S3 → SQS notification** created by Terraform.
- **Spike SP-01 validated:** a file landing in the bucket produces a message in the queue, exactly as on real AWS.
- **`up.sh`** brings everything up from scratch: cluster, images, Postgres, emulator, AWS resources and the 5 services `Ready`.
- **CI** on GitHub Actions: `go vet`, `go test`, `gradle test` and secret scanning with gitleaks on every pull request and on every push to `master`. After each merge, a job brings the derived parts of this README up to date.

### Layered infrastructure as code

```mermaid
flowchart LR
    subgraph up["up.sh"]
      direction LR
      A["00-cluster<br/>kind + ports"] --> IMG["build + kind load<br/>of the images"]
      IMG --> B["10-platform<br/>platform namespace<br/>Postgres + migrations<br/>AWS Emulator"]
      B --> H{{"emulator<br/>answers?"}}
      H --> C["20-aws<br/>bucket, queues, DLQ,<br/>policy, notification"]
      C --> D["30-apps<br/>apps namespace<br/>5 services"]
    end
```

Each folder in `infra/terraform` is a module with its own state, applied in order. `down.sh` destroys only the cluster, which takes everything with it, and clears the other modules' state.

### What phase 0 taught

Real problems that came up and became documentation in the [phase 0 guide](docs/fase-0.md) (Portuguese):

- **cgroup v1 brings the kubelet down.** Docker on WSL must run on cgroup v2 (`kernelCommandLine = cgroup_no_v1=all` in `.wslconfig`).
- **The emulator validates like real AWS.** The S3 → SQS notification is refused without a queue policy that authorizes S3, and the queue receives an `s3:TestEvent` when the notification is configured, which the consumer will have to ignore.
- **The kind provider does not register the context in `~/.kube/config`.** Without `kind export kubeconfig`, the next modules cannot find the cluster.
- **Windows reserves port ranges.** Hyper-V/WSL blocks ranges that change across boots, and 8080 fell in one (`bind: ... forbidden by its access permissions`). Host ports now sit at 18080+ with a configurable offset; `netsh interface ipv4 show excludedportrange protocol=tcp` shows the reserved ranges.
- **`set -e` + `pipefail` + a `grep` with no match** aborted the diagnosis halfway and left a cluster without its port mappings.
- **Deleting Terraform state** is only safe when the whole cluster is already gone; with it up, it leaves orphaned resources.

---

## How to run

### Prerequisites

| Tool | Note |
|---|---|
| Docker | On **cgroup v2**: `docker info --format '{{.CgroupVersion}}'` must print `2` |
| kind, kubectl | A recent kubectl (1.27 is too old) |
| Terraform ≥ 1.9 | |
| Go 1.27 and JDK 25 | Only to run and test the services outside the cluster. The engine's tests also need Docker running |
| AWS CLI v2 | Optional, to test the bucket and the queue |

The scripts are meant for Git Bash or any Linux/macOS shell. On Windows, the `.sh` files must have LF line endings.

### Up and down

```bash
./infra/scripts/up.sh     # cluster, images, Postgres, emulator, AWS and the 5 services
./infra/scripts/down.sh   # destroys the cluster and clears state
```

### Check

```bash
kubectl --context kind-credit-lab -n apps get pods     # 5 pods 1/1 Running
curl localhost:18080/health                            # api
curl localhost:18084/actuator/health                   # batch
curl -ks https://127.0.0.1:19297/__admin/health        # AWS Emulator
kubectl --context kind-credit-lab -n platform exec postgres-0 -- psql -U creditlab -d creditlab -c '\d events'
```

### Test the S3 → SQS notification

```bash
export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_REGION=us-east-1
ep="--endpoint-url https://127.0.0.1:19297 --no-verify-ssl"

echo "test line" > /tmp/test.txt
aws $ep s3 cp /tmp/test.txt s3://credit-lab-loads/F1/test.txt

url=$(aws $ep sqs get-queue-url --queue-name loads-notifications --query QueueUrl --output text)
aws $ep sqs receive-message --queue-url "$url" --max-number-of-messages 10 --wait-time-seconds 5
```

| Service | Port |
|---|---|
| api · bff · integration · projection | 18080 · 18081 · 18082 · 18083 |
| batch | 18084 |
| AWS Emulator | 19297 (HTTPS, self-signed certificate) |

Host ports are the in-cluster port plus `CREDIT_LAB_PORT_OFFSET` (default `10000`). If one of them is taken, run `CREDIT_LAB_PORT_OFFSET=20000 ./infra/scripts/up.sh`.

---

## Roadmap

From the simplest to the heaviest, one slice at a time. A credit slice runs end to end before Kafka and Debezium come in. The step-by-step plan, with each task tagged as hand-written, agent-written, doc, ADR or LinkedIn post, is in [`docs/backlog.md`](docs/backlog.md).

| Phase | Status | What goes in | What it proves |
|---|:---:|---|---|
| **0 · Structure and hygiene** | ✅ done | Go services, Kotlin engine, kind, AWS Emulator, Terraform, `up`/`down`, agent harness, CI, secrets out of Git | Reproducible local infra; an honest public repository |
| **1 · Documentation** | ✅ done | Test catalogue, simulated enablers, ADRs 001 to 006, backlog | Model the domain before the code |
| **2 · Domain map and catalogue** | 🟡 8/9 | ADR 007 (credit vocabulary), ADR 008 (Go at the edges, JVM for batch), catalogue inheritance in Go against a shared fixture | Inheritance computes exactly what the test catalogue expects |
| **3 · Credit core** | 🟡 6/9 | Pure Kotlin: Price and SAC schedules, payments, late fee and default interest, delinquency buckets, versioned eligibility | Credit rules as pure functions, tested without infrastructure |
| **4 · Event Store and first slice** | 🟡 3/16 | Events table, optimistic concurrency, API → engine end to end, k6 concurrency test. **K8s:** StatefulSet, PVC, probes, seed Job | Event Sourcing; version conflicts as an expected error |
| **5 · Batch load and live dashboard** | ⬜ | 1–2 GB payment return file, partitioned and restartable Spring Batch, line quarantine, Redis Stream → SSE dashboard. **K8s:** JVM limits, graceful shutdown | High-volume batch; resume without double processing |
| **6 · Publishing and reading** | ⬜ | Debezium, Kafka, Avro and Schema Registry, Projection and MongoDB. **K8s:** Strimzi through Helm | Outbox via CDC with no dual write; eventual CQRS |
| **7 · Policy replay** | ⬜ | Reprocess past contracts with a new eligibility policy and compare (champion/challenger) | Why Event Sourcing fits credit auditing |
| **8 · Observability** | ⬜ | Batch metrics and a trace from file to event | Operate and explain the system |

---

## Architecture evolution (backlog)

What was left for later, with the reason and the trigger to pick it up, is in [`docs/backlog-futuro.md`](docs/backlog-futuro.md) (Portuguese). Highlights:

### From lab to production

`up.sh` with `kind load` and local state serves the study, but it is not how software is shipped. The next infrastructure step (**DT-22**) is to move, in stages, to the real flow:

```mermaid
flowchart LR
    A["Today<br/>kind load + local state"] --> B["Image registry<br/>(local → ECR)"]
    B --> C["CI: build and publish<br/>tag = commit hash"]
    C --> D["Terraform with remote state,<br/>locking and separate environments"]
    D --> E["Infra pipeline<br/>plan on review, approved apply"]
    E --> F["GitOps deploy<br/>Argo CD or Flux"]
    F --> G["Ephemeral EKS<br/>(DT-19)"]
```

Secrets stay out of the code at every stage. EKS only comes in with a set budget and with Terraform destroying everything at the end.

### Evolution ideas

| Theme | Items |
|---|---|
| **Flow engine** | Branching and parallel steps (DT-21); step retry (DT-04); comparison with off-the-shelf engines such as Temporal, Camunda and Conductor (DT-18) |
| **Managed cloud** | A version with EventBridge and Step Functions instead of Kafka and Spring Batch, in a separate repository, comparing the trade-offs (DT-18) |
| **Data and volume** | Event Store snapshots (DT-08); hot and cold history (DT-09); configuration cache in Redis only if metrics ask for it (DT-11) |
| **External input** | Webhook as external input (DT-03) |
| **Operations** | RAG over the system (DT-14); BFF security (DT-15) |
| **Real AWS** | IAM lab with S3 and SQS (DT-16); certifications (DT-17) |

### Pending technical validations

| Spike | What to check |
|---|---|
| SP-02 | Emulator memory use with a ~500 MB file |
| SP-03 | Debezium on kind, with Postgres on `wal_level=logical` |
| SP-04 | Schema Registry on kind, with Avro between Go and Kotlin |

---

## Recorded decisions (ADRs)

Each ADR is in English, with a Portuguese copy in [`docs/adr/pt-br/`](docs/adr/pt-br/).

| ADR | Decision |
|---|---|
| [001](docs/adr/001-contract-identity.md) | A contract is identified by its full path plus the number that comes from the load |
| [002](docs/adr/002-configuration-inheritance.md) | Versioned, immutable flows, inherited through the hierarchy and pinned on the contract |
| [003](docs/adr/003-catalogue-registration.md) | Catalogue registered through commands and stored as events, with minimal birth |
| [004](docs/adr/004-api-integration-and-processing.md) | Integration as the single front door; Spring Batch as the engine; Avro between Go and Kotlin |
| [005](docs/adr/005-bucket-batch-load.md) | Load through a bucket with SQS notification and claim check |
| [006](docs/adr/006-event-store-and-publishing.md) | Event Store on Postgres, optimistic concurrency and outbox via CDC with Debezium |
| [007](docs/adr/007-credit-domain-map.md) | Credit vocabulary: the steps are funding request, disbursement and booking; servicing comes after the flow; eligibility is a versioned policy registered as data, and every decision is recorded |
| [008](docs/adr/008-go-at-the-edges-jvm-for-the-engine.md) | Go at the edges, JVM for the batch engine; the API resolves inheritance and serves a versioned Avro snapshot that the engine fetches by version |

Each ADR has context, decision, consequences and **alternatives considered**, including the rejected ones and why.

---

## Repository layout

```text
credit-lab/
├── app/
│   ├── api/            Go · REST, catalogue and reads
│   ├── bff/            Go · auth and SSE
│   ├── integration/    Go · front door (REST, file → Avro)
│   ├── projection/     Go · read model
│   ├── internal/       Go · shared domain (catalogue)
│   └── batch/          Kotlin · Spring Batch, the flow engine
│       └── core/       Kotlin · credit core, no Spring (Gradle module)
├── infra/
│   ├── aws-emulator/   AWS Emulator Dockerfile
│   ├── terraform/
│   │   ├── 00-cluster/   kind
│   │   ├── 10-platform/  platform namespace, Postgres, emulator
│   │   ├── 20-aws/       bucket, queues, DLQ, notification
│   │   └── 30-apps/      apps namespace + 5 services
│   └── scripts/        up.sh and down.sh
├── db/migrations/      the events table (SQL, applied by Flyway)
├── testdata/           catalogue.json, the 30-node fixture
├── docs/
│   ├── adr/                  architecture decisions (EN, with pt-br/)
│   ├── backlog.md            the step-by-step plan, phase by phase
│   ├── slices/               vertical slices: one per work session
│   ├── arquitetura.html      interactive architecture view (PT)
│   ├── fase-0.md             step-by-step guide for phase 0 (PT)
│   ├── catalogo-de-teste.md  the 30 nodes and the expected configuration (PT)
│   ├── enablers-simulados.md steps, return_code, states and texts (PT)
│   ├── backlog-futuro.md     what was left for later and when to pick it up (PT)
│   └── assets/               this README's animations
├── scripts/            check.sh, slice.sh, backlog.sh and readme.sh
├── .claude/            agent harness: hooks, skills, reviewers
├── CLAUDE.md           rules for the coding agent
└── go.mod
```

---

## How the project is run

- **One slice at a time.** Each slice in `docs/slices/` ends with something running and a closed checklist before the next one starts.
- **Document before coding.** The domain was modelled (test catalogue, enablers, ADRs) before the first business rule.
- **By hand what I must defend on a whiteboard, with an agent for the rest.** The domain core (paths listed in [`.claude/manual-paths`](.claude/manual-paths)) is written by hand, tests first. Infra, wiring between services, handlers and screens are written with Claude Code and reviewed. Agent commits carry `Co-Authored-By`. The harness lives in [`CLAUDE.md`](CLAUDE.md) and [`.claude/`](.claude).
- **Idiomatic Go first.** Standard library before external dependencies; Clean Architecture and DDD only where they do not fight Go.
- **English in the code, bilingual docs.** Code, identifiers, commits and PRs are in English. ADRs and this README have Portuguese copies, and every PR updates the README in both languages. After a merge to `master`, `scripts/readme.sh sync` rewrites the roadmap status, the ADR table and the version badges from the repository itself.
- **Problems become documentation.** Every real error in a slice goes into its notes, with symptom, cause and fix.

---

<div align="center">

Built by **[Danillo Mello](https://github.com/DanilloMello)** as an architecture lab.

</div>
