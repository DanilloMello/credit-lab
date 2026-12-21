# ADR 007 · Credit domain map

**Status:** proposed

## Context
The project started as an event-architecture lab, so its process words are generic: a flow with the steps `request`, `pay` and `recover`. Credit has names for each of these, and there is one concept the lab does not model yet: deciding who may receive credit. Naming things the way the credit market does makes the code readable to someone from a bank, and makes the posts and the README say what the system really does. The Go catalogue code already uses `fund`, `program`, `product` and `modality`, and the Kotlin credit core has not started, so this is the cheapest moment to settle the vocabulary.

## Decision
- **The catalogue levels keep their names:** fund, program, product, modality. They are short, they are already in the code, in the IDs (`F1-P1-PR1-M1`) and in the fixture, and "fund" is a real credit term. In prose, a fund is the **funding source** and a program is a **credit program**.
- **The three steps of the flow are renamed** to the credit process they stand for:

| Today | Becomes | What it covers |
|---|---|---|
| `request` | `funding-request` | asking the funding source for the money of a contract |
| `pay` | `disbursement` | releasing the money to the borrower |
| `recover` | `servicing` | installments, delinquency, payoff and settlement |

- `antifraud` and `notify` keep their names. Settlement is still not a step (ADR 002).
- **Eligibility is added.** It is a **versioned policy**, inherited through the hierarchy like the flow and the load, evaluated before the funding request. Its result is either *eligible* or *rejected with reasons*, and it is recorded in the contract events. The policy itself is code in the engine's credit core; the catalogue holds only a **reference to it (name and version)**, as it does for a flow. The API resolves the inherited reference and sends it in the effective configuration snapshot (ADR 008), and the engine evaluates the policy. This extends ADR 002: a node gets a third inheritable setting, with the same rules (the fund defines it, a node below overrides it, defining the same value as the parent is not inheriting).
- Events stay in the past tense in English (`FlowStarted`, `InstallmentPaid`, `ContractRejected`).
- **Where it applies:** new code uses the new names from this ADR on. The test catalogue fixture, the step registry, ADR 002 and the simulated enablers are updated in the same change that accepts this ADR.

## Consequences
- The vocabulary matches the credit market, and each step name says what the money does.
- Eligibility gets a place in the model before the credit core is written, so the Kotlin domain starts with it instead of adding it later.
- Cost: the step names change in the shared fixture, in the Go tests and registry, in ADR 002, in `enablers-simulados.md` and in the README. Anything already written with `request`, `pay` and `recover` has to be renamed once.
- Cost: the vocabulary becomes mixed. The levels keep generic names (`program`, `product`) while the steps use credit names, and a reader outside the project may mix up "program" with a software program.
- Cost: eligibility as a third inheritable setting enlarges ADR 002 and the catalogue commands (ADR 003) with one more definition event.

## Alternatives considered
- **Rename the levels too (funding source, credit program, credit product, loan type):** the most coherent vocabulary and the best for interviews. Rejected for now because it touches the merged Go package, the fixture, the IDs and every ADR, for names that are longer and not clearly better than `fund` and `modality`. It can be revisited if the short names cause confusion.
- **Keep the generic names and add only a glossary:** the cheapest, with no code change. Rejected because the code would still say `request`, `pay` and `recover`, which hides the credit meaning that is the point of the lab.
- **Model eligibility as a step of the flow:** simple, with no change to ADR 002. Rejected because eligibility decides *whether* a contract exists and which flow it gets, so it cannot live inside a flow that only starts after the decision. Rejected reasons also need their own record for the policy replay (phase 7).
