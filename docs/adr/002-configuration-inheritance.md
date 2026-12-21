# ADR 002 · Dynamic flows and configuration inheritance

**Status:** accepted. Amended by ADR 007 (step names, eligibility policy, settlement) and ADR 008 (who resolves the inheritance).

## Context
Each branch of the hierarchy (fund, program, product, modality) may need different processing: not only variations of the same steps, but steps and enablers that other branches do not have. A new node must start working with registration alone, no new code, inheriting what its parent defined.

## Decision

**Step registry (code)**
- The steps the engine can run, and the implementations of each one, live in code in Spring Batch: for example `funding-request` (`rest`, `file`), `disbursement`, `booking`, `antifraud` and `notify`.
- The API knows only the names, to validate registrations. Names must match on both sides.

**Flow library (data)**
- A **flow** is an **ordered, linear** list of steps, each with its implementation. Example: `default/v1` = funding-request(rest) → disbursement(rest) → booking(installments/v1).
- Each flow has a **name and version** and is **immutable** once registered. Changing a flow means registering a new version.
- Settlement is not a step. The flow grants the credit; a contract with a schedule settles when its last installment is paid (ADR 007).

**Policy library (data)**
- An **eligibility policy** has a **name and version**, holds its limits and is **immutable** once registered, like a flow (ADR 007).

**Node configuration and inheritance**
- Each node has three inheritable settings: the **flow** and the **eligibility policy** (references to name and version) and the **load** (file layout and treatment).
- **The fund defines all three.** They are the default for everything below it.
- A node below the fund can **override** any of them. What it does not override, it inherits from the nearest ancestor that defined it.
- Inheritance covers the **whole flow**: a node does not insert or remove steps from its parent's flow; it points to another flow.
- **Defining the same value as the parent is not inheriting**: the definition is the node's own and does not follow the parent's changes.
- Inheritance is **dynamic**: if the fund starts pointing to another flow, whoever inherits changes with it. Whoever points to `default/v1` does not change when `default/v2` is registered.

**Pinning on the contract**
- The flow is resolved and **pinned when the contract's flow starts**, and recorded in the `FlowStarted` event with name, version, steps and the catalogue position used. A contract never changes flow halfway.
- The load is resolved and pinned when each file arrives.
- **The API resolves the inheritance** from the catalogue in the Event Store, the source of truth, and the engine consumes the result as a versioned snapshot (ADR 008). MongoDB stores the effective configuration, with the origin of each value, for display only.

## Consequences
- A branch can have completely different processing (more steps, fewer steps, its own enablers) with registration alone.
- Several branches share the same flow without repeating its definition.
- Contract events and states become generic per step (`StepCompleted`, `StepFailed`), and the screens show the steps of the contract's flow.
- `return_code` has one position per step and a length that varies with the flow.
- A new step needs code in the engine and its name in the API. A new flow does not.

## Alternatives considered
- **Fixed flow with per-step variations:** the previous design. Rejected because it does not allow steps that only one branch has.
- **Flow defined inline on each node:** rejected, because it repeats the same definition across nodes and has no identity or version.
- **Per-step inheritance (the child inserts or swaps steps in the parent's flow):** rejected, because ordering and conflicts become hard to understand and test.
- **Branching and parallel steps:** left for later (backlog DT-21). That is already a BPMN engine.
- **Off-the-shelf engines (Temporal, Camunda, Conductor, Step Functions):** left for the cloud evolution (backlog DT-18). None of them solves inheritance through the hierarchy, which stays with the catalogue.
- **Reading configuration from MongoDB during processing:** rejected, because the read model is eventually consistent.
