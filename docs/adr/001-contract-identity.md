# ADR 001 · Contract identity

**Status:** accepted

## Context
The core of the domain is the contract, which belongs to a hierarchy with four fixed levels: fund, program, product and modality. We need to decide what uniquely identifies a contract and how its name shows up in code, files and events.

## Decision
- A contract is identified by its **full path plus its number**: `fund_id`, `program_id`, `product_id`, `modality_id` and `contract_id`.
- `contract_id` is an **integer** that comes in each line of the load file. It is unique **within the modality**. The system does not generate it.
- Node codes (`F1`, `P1`, `PR1`, `M1`) are unique **only among siblings**. A node's path is the composition of its ancestors' codes: `F1-P1-PR1-M1`.
- The contract's stream in the Event Store uses the path and the number in its id, for example `contract-F1-P1-PR1-M1-42`.
- Catalogue and contract are **separate aggregates**. Each catalogue node is an aggregate of its own, with a reference to its parent.

## Consequences
- The load file already carries everything that identifies the contract, with no id generation step.
- Two contracts with the same number in different modalities are different contracts.
- A contract that already exists in a load is treated as a duplicate, by the path + number key.
- The test file generator numbers contracts sequentially within each modality.

## Alternatives considered
- **System-generated UUID:** rejected, because the number comes from outside (the load) and the system has nothing to generate.
- **Globally unique number:** rejected, because the natural uniqueness is within the modality, and requiring global uniqueness would create a rule the file does not follow.
- **Globally unique node codes:** rejected, because it makes codes long and couples different branches of the hierarchy.
