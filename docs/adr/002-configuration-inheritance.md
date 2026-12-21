# ADR 002 · Dynamic flows and configuration inheritance

**Status:** accepted. The bullet on how processing reads the catalogue is superseded in part by ADR 008 (proposed).

## Context
Each branch of the hierarchy (fund, program, product, modality) may need different processing: not only variations of the same steps, but steps and enablers that other branches do not have. A new node must start working with registration alone, no new code, inheriting what its parent defined.

## Decision

**Step registry (code)**
- The steps the engine can run, and the implementations of each one, live in code in Spring Batch: for example `request` (`rest`, `file`), `pay`, `recover`, `antifraud` and `notify`.
- The API knows only the names, to validate registrations. Names must match on both sides.

**Flow library (data)**
- A **flow** is an **ordered, linear** list of steps, each with its implementation. Example: `default/v1` = request(rest) → pay(rest) → recover(installments/v1).
- Each flow has a **name and version** and is **immutable** once registered. Changing a flow means registering a new version.
- Settlement is not a step: it happens on its own when every step of the flow succeeds.

**Node configuration and inheritance**
- Each node has two inheritable settings: the **flow** (a reference to name and version) and the **load** (file layout and treatment).
- **The fund defines both.** They are the default for everything below it.
- A node below the fund can **override** the flow, the load or both. What it does not override, it inherits from the nearest ancestor that defined it.
- Inheritance covers the **whole flow**: a node does not insert or remove steps from its parent's flow; it points to another flow.
- **Defining the same value as the parent is not inheriting**: the definition is the node's own and does not follow the parent's changes.
- Inheritance is **dynamic**: if the fund starts pointing to another flow, whoever inherits changes with it. Whoever points to `default/v1` does not change when `default/v2` is registered.

**Pinning on the contract**
- The flow is resolved and **pinned when the contract's flow starts**, and recorded in the `FlowStarted` event with name, version, steps and the catalogue position used. A contract never changes flow halfway.
- The load is resolved and pinned when each file arrives.
- Processing **reads the catalogue from the Event Store**, the source of truth, and resolves inheritance in memory (ADR 008 proposes that the API resolves it and the engine consumes a versioned snapshot instead). MongoDB stores the effective configuration, with the origin of each value, for display only.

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
