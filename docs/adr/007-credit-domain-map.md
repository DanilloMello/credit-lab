# ADR 007 · Credit domain map

**Status:** accepted

## Context
The project started as an event-architecture lab, so its process words were generic: a flow with the steps `request`, `pay` and `recover`. Credit has names for each of these, and there is one concept the lab does not model yet: deciding who may receive credit. Naming things the way the credit market does makes the code readable to someone from a bank, and makes the posts and the README say what the system really does. The Go catalogue code already uses `fund`, `program`, `product` and `modality`, and the Kotlin credit core has no code yet, so this is the cheapest moment to settle the vocabulary.

## Decision
- **The catalogue levels keep their names:** fund, program, product, modality. They are short, they are already in the code, in the IDs (`F1-P1-PR1-M1`) and in the fixture, and "fund" is a real credit term. In prose, a fund is the **funding source** and a program is a **credit program**.
- **The three steps of the flow are renamed** to the credit process they stand for:

| Before | Now | What it covers |
|---|---|---|
| `request` | `funding-request` | asking the funding source for the money of a contract |
| `pay` | `disbursement` | releasing the money to the borrower |
| `recover` | `booking` | creating the repayment schedule and activating the contract |

- `antifraud` and `notify` keep their names.
- **Servicing is not a step.** It is what happens after the flow, for months: installments, delinquency and payoff. The flow grants the credit and ends; the contract is then **active**, and it is **settled** when its last installment is paid. A flow with no `booking` (`direct-payment/v1`) creates no installments, so its contract settles when the flow ends.
- **Eligibility is added**, as a decision made before the flow starts:
  - The **policy is data**, versioned and immutable like a flow: a name, a version and its limits (age, income, commitment, score, principal). It is registered in the catalogue (ADR 003). How the limits are evaluated is code, in the engine's credit core.
  - It is a **third inheritable setting** (ADR 002). The API resolves it and sends it in the snapshot **with its limits** (ADR 008), so the engine looks nothing up.
  - The result is *approved* or *rejected with every reason*. `FlowStarted` only follows an approval.
  - **Both results are recorded** in the contract's stream (`ContractApproved`, `ContractRejected`), with the policy name and version, the catalogue version and the **facts evaluated**: age, income, score, principal and installment. Without the facts, and without the rejected contracts, the policy replay (phase 7) has nothing to compare.
- Events stay in the past tense in English (`ContractApproved`, `ContractRejected`, `FlowStarted`, `ContractBooked`, `InstallmentPaid`, `ContractSettled`).
- **Where it applies:** ADRs 002 to 005, the test catalogue document, the simulated enablers and the READMEs change together with the acceptance of this ADR. The fixture `testdata/catalogue.json` still has the old step names: it changes together with the hand-written Go test that registers a flow against it (backlog, phase 2).

## Consequences
- The vocabulary matches the credit market, and each step name says what the money does.
- Eligibility gets a place in the model before the credit core is written, so the Kotlin domain starts with it instead of adding it later.
- A new policy is a registration, with no deploy, and phase 7 can compare two versions on the facts already recorded.
- Cost: the step names change in the shared fixture, in the ADRs, in `enablers-simulados.md` and in the README.
- Cost: the vocabulary becomes mixed. The levels keep generic names (`program`, `product`) while the steps use credit names, and a reader outside the project may mix up "program" with a software program.
- Cost: eligibility as a third inheritable setting enlarges the Go catalogue, the fixture and the catalogue commands (ADR 003).
- Cost: a new **kind** of rule still needs code, in the engine and in the policy's format.
- Cost: the load line (ADR 005) does not carry the applicant's data or the credit terms yet. The layouts gain those fields in phase 4.
- Cost: age, income and score stay in an event that is never erased. The data here is made up; with real people it would need an answer to the right to erasure, such as encryption with a key per person.

## Alternatives considered
- **Rename the levels too (funding source, credit program, credit product, loan type):** the most coherent vocabulary and the best for interviews. Rejected for now because it touches the merged Go package, the fixture, the IDs and every ADR, for names that are longer and not clearly better than `fund` and `modality`. It can be revisited if the short names cause confusion.
- **Keep the generic names and add only a glossary:** the cheapest, with no code change. Rejected because the code would still say `request`, `pay` and `recover`, which hides the credit meaning that is the point of the lab.
- **Model eligibility as a step of the flow:** simple, with no change to ADR 002. Rejected because eligibility decides *whether* the flow starts, so it cannot live inside it. The decision also needs its own record for the policy replay (phase 7).
- **Policy as code in the engine, with only its name in the catalogue:** no limits to register or send. Rejected because every new limit would need a deploy, which is what the catalogue exists to avoid, and the engine and the API would have to agree on the names.
- **`servicing` as the last step:** the first draft of this ADR. Rejected because a step succeeds or fails within one run of the flow, while servicing lasts as long as the contract.
