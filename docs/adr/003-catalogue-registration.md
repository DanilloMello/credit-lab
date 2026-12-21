# ADR 003 · Catalogue registration

**Status:** accepted

## Context
The catalogue is the fund > program > product > modality tree, the flow and policy libraries and each node's configuration (ADR 002). We need to define how it is registered and stored.

## Decision
- The catalogue is registered through **commands** and stored as **events**. No configuration file is a source of truth.

**Commands and events**

| Command | Event | Notes |
|---|---|---|
| `RegisterFlow` | `FlowRegistered` | name, version and steps with implementation. Name and version unique, never changed afterwards |
| `RegisterPolicy` | `PolicyRegistered` | name, version and limits (ADR 007). Same rule as the flow: never changed afterwards |
| `RegisterFund` | `FundRegistered` (and the minimal children's events) | already carrying the fund's flow, policy and load |
| `RegisterProgram` | `ProgramRegistered` (and minimal children) | |
| `RegisterProduct` | `ProductRegistered` (and minimal child) | |
| `RegisterModality` | `ModalityRegistered` | |
| `DefineFlow` | `FlowDefined` | node points to a flow (name and version) |
| `RemoveFlow` | `FlowRemoved` | only below the fund; the node inherits again |
| `DefinePolicy` | `PolicyDefined` | node points to a policy (name and version) |
| `RemovePolicy` | `PolicyRemoved` | only below the fund |
| `DefineLoad` | `LoadDefined` | layout and treatment |
| `RemoveLoad` | `LoadRemoved` | only below the fund |

**Rules**
- **Minimal birth:** a fund is born with 1 program, 1 product and 1 modality. A program is born with 1 product and 1 modality. A product is born with 1 modality. A modality is born alone.
- **One command, one transaction:** birth events are written together in Postgres, in different streams.
- The fund's flow, policy and load go **inside the `FundRegistered` event**.
- Each flow version and each policy version is an aggregate of its own, immutable.
- **Catalogue writes run one at a time**, so the global position identifies one single state of the catalogue (ADR 006).
- The **API is the only writer** of catalogue events.
- The test catalogue JSON is **only input for the seed**, which sends the commands through the API (flows and policies first, then funds). The seed never writes straight to the databases.

**API validations**
- Minimal birth, fund with flow, policy and load, and codes unique among siblings.
- On `RegisterFlow`: at least one step, steps and implementations present in the registry, no repeated step.
- On `RegisterPolicy`: limits present and consistent (for example, minimum age not above the maximum).
- On `DefineFlow` and `DefinePolicy`: the flow or the policy (name and version) exists.

## Consequences
- A new fund is born navigable and fully configured.
- The history of how the catalogue evolved stays in the Event Store.
- The seed exercises the same path a real user would.

## Alternatives considered
- **JSON file as the source of truth:** rejected, because it loses history and departs from the event model.
- **One command per node:** rejected, because it would allow funds without a program, product or modality.
- **Allowing a registered flow to change:** rejected, because contracts in progress and nodes pointing to it would change without noticing. A change becomes a new version.

## See also
Concurrency control and publishing events to Kafka: ADR 006.
